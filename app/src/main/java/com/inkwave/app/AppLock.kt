package com.inkwave.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AppLockPrefs {
    private const val FILE = "inkwave_app_lock"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", false)

    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = derive(pin, salt)
        prefs(c).edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean("enabled", true)
            .remove("fails")
            .remove("until")
            .remove("untilE")
            .remove("waitMs")
            .remove("boot")
            .remove("savedE")
            .apply()
    }

    fun verify(c: Context, pin: String): Boolean {
        val saltText = prefs(c).getString("salt", null) ?: return false
        val hashText = prefs(c).getString("hash", null) ?: return false
        return try {
            val salt = Base64.decode(saltText, Base64.NO_WRAP)
            val expected = Base64.decode(hashText, Base64.NO_WRAP)
            MessageDigest.isEqual(expected, derive(pin, salt))
        } catch (_: Exception) {
            false
        }
    }

    fun delayMs(c: Context): Long = LockDelay.valid(prefs(c).getLong("delayMs", 0L))
    fun setDelayMs(c: Context, ms: Long) { prefs(c).edit().putLong("delayMs", LockDelay.valid(ms)).apply() }
    fun autoBio(c: Context): Boolean = prefs(c).getBoolean("autoBio", true)
    fun setAutoBio(c: Context, on: Boolean) { prefs(c).edit().putBoolean("autoBio", on).apply() }

    fun disable(c: Context) { prefs(c).edit().clear().apply() }

    // Wrong PIN protection: after 5 wrong tries wait 30 seconds, after 7 two minutes, after 9 ten minutes.
    // The wait uses the phone's elapsed time, so changing the clock does nothing. After a restart the wait starts again.
    private fun bootId(c: Context): Int = try {
        android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
    } catch (_: Exception) {
        -1
    }

    private fun readState(p: android.content.SharedPreferences, now: Long, boot: Int): LockoutLogic.State {
        val fails = p.getInt("fails", 0)
        if (p.contains("untilE")) {
            return LockoutLogic.State(fails, p.getLong("untilE", 0L), p.getLong("waitMs", 0L), p.getInt("boot", -1), p.getLong("savedE", 0L))
        }
        // Older versions saved a wall clock time. Use it once and move to the new way.
        val old = p.getLong("until", 0L)
        if (old > 0L) {
            val left = (old - System.currentTimeMillis()).coerceIn(0L, MAX_WAIT_MS)
            return LockoutLogic.State(fails, if (left > 0L) now + left else 0L, left, boot, now)
        }
        return LockoutLogic.State(fails, 0L, 0L, boot, now)
    }

    private fun writeState(p: android.content.SharedPreferences, s: LockoutLogic.State) {
        // commit(): the state must be saved even if the app is killed right after.
        p.edit().putInt("fails", s.fails).putLong("untilE", s.untilElapsed).putLong("waitMs", s.waitMs)
            .putInt("boot", s.boot).putLong("savedE", s.savedElapsed).remove("until").commit()
    }

    fun lockedMs(c: Context): Long {
        val p = prefs(c)
        val now = android.os.SystemClock.elapsedRealtime()
        val boot = bootId(c)
        val s = readState(p, now, boot)
        val r = LockoutLogic.check(s, now, boot)
        if (r.second !== s) writeState(p, r.second)
        return r.first
    }

    fun registerFail(c: Context) {
        val p = prefs(c)
        val f = p.getInt("fails", 0) + 1
        writeState(p, LockoutLogic.afterFail(f, android.os.SystemClock.elapsedRealtime(), bootId(c)))
    }

    const val MAX_WAIT_MS = LockoutLogic.MAX_WAIT_MS

    /** Wait after the given number of wrong tries in a row. */
    fun waitMsForFails(fails: Int): Long = LockoutLogic.waitMsForFails(fails)

    fun clearFails(c: Context) {
        prefs(c).edit().remove("fails").remove("until").remove("untilE").remove("waitMs").remove("boot").remove("savedE").apply()
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

class InkWaveApplication : Application(), Application.ActivityLifecycleCallbacks {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashNote.install(base)
        Diag.init(base)
    }

    private var startedActivities = 0
    private var sessionUnlocked = false
    private var launchingLock = false
    private var leftAt = 0L

    companion object {
        @Volatile var inForeground = false
        @Volatile var lockScreenVisible = false
    }

    override fun onCreate() {
        super.onCreate()
        AppLang.apply(this)
        // Temporary copies of documents from an earlier run are removed before any screen can make new ones.
        TempFiles.sweepAll(cacheDir)
        // a restore cut off half way: put the original document back
        BackupArchive.recoverInterrupted(filesDir)
        // one time: a saved Dark was most likely only the old default, so start from System
        try {
            val tp = getSharedPreferences("inkwave_theme", Context.MODE_PRIVATE)
            if (!tp.getBoolean("sysMode1", false)) {
                val e = tp.edit()
                if (tp.getString("mode", null) == "DARK") e.putString("mode", "SYSTEM")
                e.putBoolean("sysMode1", true).apply()
            }
        } catch (_: Exception) {
        }
        Mx.attach(this)
        registerActivityLifecycleCallbacks(this)
    }
    fun unlockSession() { sessionUnlocked = true; launchingLock = false }

    private val covers = java.util.WeakHashMap<Activity, android.view.View>()

    // While the app is locked an opaque cover sits above the screen, so nothing shows before the lock screen appears.
    private fun cover(activity: Activity) {
        if (activity is AppLockActivity || covers.containsKey(activity)) return
        try {
            val root = activity.window.decorView as? android.view.ViewGroup ?: return
            val v = android.view.View(activity)
            v.setBackgroundColor(nativeInkPalette(activity).bg)
            v.isClickable = true
            v.isFocusable = true
            root.addView(v, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
            covers[activity] = v
            // Safety: never keep the cover if the lock screen did not appear.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (!sessionUnlocked && !lockScreenVisible) uncover(activity)
            }, 4000L)
        } catch (_: Exception) {
        }
    }

    private fun uncover(activity: Activity) {
        val v = covers.remove(activity) ?: return
        try {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
        } catch (_: Exception) {
        }
    }

    override fun onActivityResumed(activity: Activity) {
        // While App Lock is on, hide screens from screenshots and the recent apps preview.
        try {
            if (AppLockPrefs.enabled(this)) activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            else activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } catch (_: Exception) {
        }
        if (activity is AppLockActivity) return
        if (AppLockPrefs.enabled(this) && !sessionUnlocked) cover(activity) else uncover(activity)
        if (AppLockPrefs.enabled(this) && !sessionUnlocked && !launchingLock) {
            launchingLock = true
            try { activity.startActivity(Intent(activity, AppLockActivity::class.java)) }
            catch (_: Exception) { launchingLock = false; uncover(activity) }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) {
            launchingLock = false
            // Back after leaving the app: stay open only inside the chosen delay.
            if (sessionUnlocked && !LockDelay.keepUnlocked(AppLockPrefs.delayMs(this), leftAt, android.os.SystemClock.elapsedRealtime())) sessionUnlocked = false
        }
        startedActivities++
        inForeground = true
        if (AppLockPrefs.enabled(this) && !sessionUnlocked) cover(activity)
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0) {
            leftAt = android.os.SystemClock.elapsedRealtime()
            // With no delay the app locks at once. With a delay it is decided when you come back.
            if (AppLockPrefs.delayMs(this) <= 0L) sessionUnlocked = false
            launchingLock = false
            inForeground = false
        }
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) { covers.remove(activity) }
}

// ---------- unlock screen ----------

class AppLockActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The lock screen must not be dismissible with the back button.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val canBio = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        setContent {
            val ctx = LocalContext.current
            val cfg = remember { ThemeStore.load(ctx) }
            InkWaveTheme(cfg) {
                InkSystemBars()
                AlLockScreen(canBio, { unlocked() }, { showBiometric() })
            }
        }
        // Ask for the fingerprint straight away, so you do not have to tap first. The PIN pad stays under it.
        if (canBio && savedInstanceState == null && AppLockPrefs.autoBio(this) && AppLockPrefs.lockedMs(this) <= 0L) {
            window.decorView.post { if (!isFinishing) showBiometric() }
        }
    }

    override fun onStart() {
        super.onStart()
        InkWaveApplication.lockScreenVisible = true
    }

    override fun onStop() {
        super.onStop()
        InkWaveApplication.lockScreenVisible = false
    }

    private fun unlocked() {
        (application as InkWaveApplication).unlockSession()
        finish()
    }

    private fun showBiometric() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                unlocked()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED) {
                    Toast.makeText(this@AppLockActivity, errString, Toast.LENGTH_SHORT).show()
                }
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(tr("Unlock InkWave", "Разблокировать InkWave"))
            .setSubtitle(tr("Verify your identity", "Подтвердите свою личность"))
            .setNegativeButtonText(tr("Use PIN instead", "Использовать PIN"))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }

}

@Composable
private fun AlLockScreen(canBio: Boolean, onUnlocked: () -> Unit, onBio: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var wait by remember { mutableStateOf(AppLockPrefs.lockedMs(ctx)) }
    LaunchedEffect(wait > 0L) {
        while (wait > 0L) {
            delay(1000)
            wait = AppLockPrefs.lockedMs(ctx)
        }
    }
    fun submit() {
        if (busy || wait > 0L || pin.length !in 4..6) return
        busy = true
        val attempt = pin
        scope.launch {
            val ok = withContext(Dispatchers.Default) { AppLockPrefs.verify(ctx, attempt) }
            if (ok) {
                AppLockPrefs.clearFails(ctx)
                onUnlocked()
            } else {
                AppLockPrefs.registerFail(ctx)
                wait = AppLockPrefs.lockedMs(ctx)
                pin = ""
                msg = tr("Incorrect PIN", "Неверный PIN")
                busy = false
            }
        }
    }
    fun add(d: String) {
        if (busy || wait > 0L || pin.length >= 6) return
        pin += d
        msg = ""
        if (pin.length == 6) submit()
    }
    val status = if (wait > 0L) {
        val s = ((wait + 999L) / 1000L).toInt()
        tr("Too many tries. Try again in ", "Слишком много попыток. Повторите через ") + String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    } else msg
    Box(Modifier.fillMaxSize().background(c.bg)) {
        AlEntry(
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
            subtitle = tr("Your documents are protected", "Ваши документы защищены"),
            pin = pin,
            msg = status,
            onDigit = { add(it) },
            onDelete = { if (!busy && pin.isNotEmpty()) { pin = pin.dropLast(1); msg = "" } },
            onOk = { submit() },
            header = {
                Entrance(0) {
                    InkText("InkWave", size = 40, weight = FontWeight.Bold, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            },
            footer = {
                if (canBio) InkButton(tr("Use fingerprint or biometrics", "Использовать отпечаток или биометрию"), onBio, filled = false)
            }
        )
    }
}

// ---------- settings screen ----------

class AppLockSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val ctx = LocalContext.current
            val cfg = remember { ThemeStore.load(ctx) }
            InkWaveTheme(cfg) {
                InkSystemBars()
                AlSettingsScreen { finish() }
            }
        }
    }
}

@Composable
private fun AlSettingsScreen(onBack: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AppLockPrefs.enabled(ctx)) }
    // step: 0 home, 1 confirm current PIN to change, 2 confirm current PIN to disable, 3 new PIN, 4 repeat new PIN
    var step by remember { mutableStateOf(0) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var delayMs by remember { mutableStateOf(AppLockPrefs.delayMs(ctx)) }
    var autoBio by remember { mutableStateOf(AppLockPrefs.autoBio(ctx)) }
    var delayDlg by remember { mutableStateOf(false) }
    val canBioHere = remember { BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS }
    fun delayLabel(ms: Long): String = when (ms) {
        0L -> tr("Immediately", "Сразу")
        30000L -> tr("After 30 seconds", "Через 30 секунд")
        60000L -> tr("After 1 minute", "Через 1 минуту")
        300000L -> tr("After 5 minutes", "Через 5 минут")
        else -> tr("After 15 minutes", "Через 15 минут")
    }
    fun reset() {
        step = 0
        pin = ""
        first = ""
        msg = ""
        busy = false
    }
    fun say(text: String) { Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show() }
    fun session() { (ctx.applicationContext as InkWaveApplication).unlockSession() }
    fun submit() {
        if (busy) return
        if (AppLockPrefs.lockedMs(ctx) > 0L) {
            pin = ""
            msg = tr("Too many tries. Please wait a little.", "Слишком много попыток. Подождите немного.")
            return
        }
        if (pin.length !in 4..6) {
            msg = tr("Use 4 to 6 digits", "Используйте от 4 до 6 цифр")
            return
        }
        val attempt = pin
        if (step == 1 || step == 2) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { AppLockPrefs.verify(ctx, attempt) }
                busy = false
                pin = ""
                if (ok) {
                    AppLockPrefs.clearFails(ctx)
                    msg = ""
                    if (step == 1) {
                        step = 3
                    } else {
                        AppLockPrefs.disable(ctx)
                        session()
                        enabled = false
                        reset()
                        say(tr("App Lock disabled", "Блокировка отключена"))
                    }
                } else {
                    AppLockPrefs.registerFail(ctx)
                    msg = tr("Incorrect PIN", "Неверный PIN")
                }
            }
        } else if (step == 3) {
            first = attempt
            pin = ""
            msg = ""
            step = 4
        } else if (step == 4) {
            if (attempt == first) {
                busy = true
                scope.launch {
                    withContext(Dispatchers.Default) { AppLockPrefs.setPin(ctx, attempt) }
                    session()
                    enabled = true
                    reset()
                    say(tr("App Lock enabled", "Блокировка включена"))
                }
            } else {
                pin = ""
                first = ""
                msg = tr("PINs do not match. Try again.", "PIN-коды не совпадают. Попробуйте снова.")
                step = 3
            }
        }
    }
    fun add(d: String) {
        if (busy || pin.length >= 6) return
        pin += d
        msg = ""
        if (pin.length == 6 && (step == 1 || step == 2)) submit()
    }
    BackHandler(enabled = step != 0) { reset() }
    if (delayDlg) {
        ScDialog(
            title = tr("Lock when I leave", "Блокировать после выхода"),
            onDismiss = { delayDlg = false },
            dismiss = { ScTextBtn(tr("Close", "Закрыть"), { delayDlg = false }) }
        ) {
            Column {
                for (ms in LockDelay.CHOICES) {
                    ScChoice(delayLabel(ms), delayMs == ms) {
                        delayMs = ms
                        AppLockPrefs.setDelayMs(ctx, ms)
                        delayDlg = false
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            val title = when (step) {
                1, 2 -> tr("Confirm it's you", "Подтвердите, что это вы")
                3 -> tr("New PIN", "Новый PIN")
                4 -> tr("Confirm PIN", "Повторите PIN")
                else -> tr("App Lock", "Блокировка приложения")
            }
            AlHeader(title) { if (step == 0) onBack() else reset() }
            if (step == 0) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Entrance(0) {
                        InkGroup {
                            InkRow(
                                RowPos.FIRST,
                                if (enabled) tr("App Lock is on", "Блокировка включена") else tr("App Lock is off", "Блокировка выключена"),
                                if (enabled) tr("InkWave locks again when you leave the app.", "InkWave снова блокируется после выхода из приложения.")
                                else tr("Protect all InkWave screens with a 4 to 6 digit PIN. Fingerprint can also be used.", "Защитите все экраны InkWave PIN-кодом из 4–6 цифр. Можно также использовать отпечаток."),
                                icon = { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) }
                            )
                        }
                    }
                    Entrance(1) {
                        InkGroup {
                            if (enabled) {
                                InkRow(
                                    RowPos.FIRST,
                                    tr("Lock when I leave", "Блокировать после выхода"),
                                    delayLabel(delayMs),
                                    modifier = Modifier.inkClick { delayDlg = true },
                                    icon = { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) },
                                    action = true, chevron = true
                                )
                                if (canBioHere) {
                                    InkToggleRow(
                                        RowPos.MIDDLE,
                                        tr("Fingerprint on start", "Отпечаток при запуске"),
                                        tr("Ask for your fingerprint or face as soon as the lock screen opens. The PIN pad is always there too.", "Сразу просить отпечаток или лицо при открытии экрана блокировки. PIN тоже всегда доступен."),
                                        autoBio,
                                        { autoBio = it; AppLockPrefs.setAutoBio(ctx, it) },
                                        { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                    )
                                }
                                InkRow(
                                    RowPos.MIDDLE,
                                    tr("Change PIN", "Изменить PIN"),
                                    tr("Confirm your current PIN, then choose a new one.", "Подтвердите текущий PIN, затем задайте новый."),
                                    modifier = Modifier.inkClick { pin = ""; msg = ""; step = 1 },
                                    icon = { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) },
                                    action = true, chevron = true
                                )
                                InkRow(
                                    RowPos.LAST,
                                    tr("Disable App Lock", "Отключить блокировку"),
                                    tr("Turn off the lock after confirming your current PIN.", "Отключите блокировку после подтверждения текущего PIN."),
                                    modifier = Modifier.inkClick { pin = ""; msg = ""; step = 2 },
                                    icon = { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) },
                                    action = true, chevron = true
                                )
                            } else {
                                InkRow(
                                    RowPos.FIRST,
                                    tr("Set PIN and enable App Lock", "Задать PIN и включить блокировку"),
                                    tr("Choose a private 4 to 6 digit code. InkWave keeps a salted hash, never the PIN itself.", "Задайте личный PIN из 4–6 цифр. InkWave хранит хеш с солью, а не сам PIN."),
                                    modifier = Modifier.inkClick { pin = ""; msg = ""; step = 3 },
                                    icon = { InkIcon(IconKind.LOCK, c.onPrimaryContainer, Modifier.size(24.dp)) },
                                    action = true, chevron = true
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            } else {
                val sub = when (step) {
                    1, 2 -> tr("Enter your current PIN", "Введите текущий PIN")
                    3 -> tr("Choose a new PIN, 4 to 6 digits", "Выберите новый PIN из 4–6 цифр")
                    else -> tr("Enter the same PIN again", "Введите тот же PIN ещё раз")
                }
                AlEntry(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    subtitle = sub,
                    pin = pin,
                    msg = msg,
                    onDigit = { add(it) },
                    onDelete = { if (!busy && pin.isNotEmpty()) { pin = pin.dropLast(1); msg = "" } },
                    onOk = { submit() },
                    header = {},
                    footer = {}
                )
            }
        }
    }
}

// ---------- shared pieces ----------

@Composable
private fun AlHeader(title: String, onBack: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(c.surface2).inkClick(onClick = onBack).semantics { contentDescription = tr("Back", "Назад") },
            contentAlignment = Alignment.Center
        ) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
        Spacer(Modifier.width(12.dp))
        InkText(title, size = 30, weight = FontWeight.Bold)
    }
}

@Composable
private fun AlEntry(
    modifier: Modifier,
    subtitle: String,
    pin: String,
    msg: String,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onOk: () -> Unit,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit
) {
    val c = Ink.colors
    Column(modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        header()
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            InkText(subtitle, size = 16, color = c.primary, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(26.dp))
        AlDots(pin.length)
        Spacer(Modifier.height(14.dp))
        InkText(msg, size = 14, color = c.subtle, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(40.dp))
        Spacer(Modifier.weight(1f))
        AlPad(onDigit, onDelete, onOk)
        Spacer(Modifier.height(14.dp))
        footer()
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun AlDots(count: Int) {
    val c = Ink.colors
    Row(
        Modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 6) {
            val on = i < count
            val sz by animateDpAsState(if (on) 20.dp else 12.dp, spring(dampingRatio = 0.6f, stiffness = 800f), label = "pinDot")
            val col by animateColorAsState(if (on) c.primary else c.surface3, label = "pinDotColor")
            Box(Modifier.size(sz).background(col, CircleShape))
        }
    }
}

@Composable
private fun AlPad(onDigit: (String) -> Unit, onDelete: () -> Unit, onOk: () -> Unit) {
    val c = Ink.colors
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (r in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (d in r) {
                    AlKey(Modifier.weight(1f), { onDigit(d) }, 0) {
                        InkText(d, size = 28, weight = FontWeight.Bold)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AlKey(Modifier.weight(1f).semantics { contentDescription = tr("Delete", "Удалить") }, onDelete, 1) { InkIcon(IconKind.BACK, c.text, Modifier.size(26.dp)) }
            AlKey(Modifier.weight(1f), { onDigit("0") }, 0) { InkText("0", size = 28, weight = FontWeight.Bold) }
            AlKey(Modifier.weight(1f), onOk, 2) { InkText("OK", size = 22, weight = FontWeight.Bold, color = c.onPrimary) }
        }
    }
}

@Composable
private fun AlKey(modifier: Modifier, onClick: () -> Unit, tone: Int, content: @Composable () -> Unit) {
    val c = Ink.colors
    val fill = when (tone) {
        1 -> c.surface3
        2 -> c.primary
        else -> c.surface2
    }
    Box(
        modifier.height(68.dp).clip(RoundedCornerShape(34.dp)).background(fill).inkClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}
