package com.inkwave.app

import android.app.Activity
import android.app.Application
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import android.util.Base64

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

    fun disable(c: Context) { prefs(c).edit().clear().apply() }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

class InkWaveApplication : Application(), Application.ActivityLifecycleCallbacks {
    private var startedActivities = 0
    private var sessionUnlocked = false
    private var launchingLock = false

    override fun onCreate() { super.onCreate(); registerActivityLifecycleCallbacks(this) }
    fun unlockSession() { sessionUnlocked = true; launchingLock = false }

    override fun onActivityResumed(activity: Activity) {
        if (activity is AppLockActivity) return
        if (AppLockPrefs.enabled(this) && !sessionUnlocked && !launchingLock) {
            launchingLock = true
            try { activity.startActivity(Intent(activity, AppLockActivity::class.java)) }
            catch (_: Exception) { launchingLock = false }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) launchingLock = false
        startedActivities++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0) { sessionUnlocked = false; launchingLock = false }
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

class AppLockActivity : FragmentActivity() {
    private lateinit var pinInput: EditText
    private val palette by lazy { nativeInkPalette(this) }
    private val bg get() = palette.bg
    private val accent get() = palette.primary
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(42), dp(28), dp(28))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "InkWave"; textSize = 34f; setTextColor(palette.text); gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(this).apply {
            text = tr("Your documents are protected", "Ваши документы защищены")
            textSize = 17f; setTextColor(accent); gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(24))
        }, LinearLayout.LayoutParams(-1, -2))
        pinInput = EditText(this).apply {
            hint = tr("Enter your 4–6 digit PIN", "Введите PIN из 4–6 цифр")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(6))
            setSingleLine(true); setTextColor(palette.text); setHintTextColor(palette.subtle); gravity = Gravity.CENTER
        }
        root.addView(pinInput, LinearLayout.LayoutParams(-1, dp(56)))
        root.addView(actionButton(tr("Unlock with PIN", "Разблокировать по PIN")) { checkPin() }, buttonParams())
        if (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
            root.addView(actionButton(tr("Use fingerprint / biometrics", "Использовать отпечаток / биометрию")) { showBiometric() }, buttonParams())
        }
        root.addView(TextView(this).apply {
            text = tr("Only your PIN or an enrolled device biometric can unlock InkWave.", "Разблокировать InkWave можно только PIN-кодом или зарегистрированной биометрией устройства.")
            textSize = 13f; setTextColor(palette.subtle); gravity = Gravity.CENTER; setPadding(0, dp(20), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun buttonParams() = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(12) }
    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply { text = label; isAllCaps = false; setTextColor(palette.onPrimary); backgroundTintList = android.content.res.ColorStateList.valueOf(palette.primary); setOnClickListener { action() } }

    private fun checkPin() {
        val pin = pinInput.text?.toString().orEmpty()
        if (pin.length !in 4..6) { pinInput.error = tr("Enter 4 to 6 digits", "Введите от 4 до 6 цифр"); return }
        if (AppLockPrefs.verify(this, pin)) {
            (application as InkWaveApplication).unlockSession()
            finish()
        } else {
            pinInput.setText("")
            Toast.makeText(this, tr("Incorrect PIN", "Неверный PIN"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showBiometric() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                (application as InkWaveApplication).unlockSession()
                finish()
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() {}
}

class AppLockSettingsActivity : Activity() {
    private val palette by lazy { nativeInkPalette(this) }
    private val bg get() = palette.bg
    private val accent get() = palette.primary
    private lateinit var root: LinearLayout
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        render()
    }

    private fun render() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = tr("App Lock", "Блокировка приложения"); textSize = 30f; setTextColor(palette.text); setPadding(0, 0, 0, dp(16))
        })
        root.addView(TextView(this).apply {
            text = if (AppLockPrefs.enabled(this@AppLockSettingsActivity))
                tr("App Lock is enabled. InkWave locks again when you leave the app.", "Блокировка включена. InkWave снова блокируется после выхода из приложения.")
            else tr("Protect all InkWave screens with a 4–6 digit PIN. Fingerprint or other supported biometrics can also be used.", "Защитите все экраны InkWave PIN-кодом из 4–6 цифр. Также можно использовать отпечаток или другую поддерживаемую биометрию.")
            textSize = 15f; setTextColor(palette.subtle); setPadding(dp(16), dp(16), dp(16), dp(16)); background = android.graphics.drawable.GradientDrawable().apply { setColor(palette.surface2); cornerRadius = dp(24).toFloat() }; setLineSpacing(dp(3).toFloat(), 1f)
        })
        if (AppLockPrefs.enabled(this)) {
            root.addView(actionButton(tr("Change PIN", "Изменить PIN")) { verifyCurrent { showSetPin() } }, buttonParams())
            root.addView(actionButton(tr("Disable App Lock", "Отключить блокировку")) {
                verifyCurrent {
                    AlertDialog.Builder(this)
                        .setTitle(tr("Disable App Lock?", "Отключить блокировку?"))
                        .setMessage(tr("InkWave will no longer ask for your PIN when opened.", "InkWave больше не будет запрашивать PIN при открытии."))
                        .setNegativeButton(tr("Cancel", "Отмена"), null)
                        .setPositiveButton(tr("Disable", "Отключить")) { _, _ ->
                            AppLockPrefs.disable(this)
                            (application as InkWaveApplication).unlockSession()
                            Toast.makeText(this, tr("App Lock disabled", "Блокировка отключена"), Toast.LENGTH_SHORT).show()
                            render()
                        }.show()
                }
            }, buttonParams())
        } else {
            root.addView(actionButton(tr("Set PIN and enable App Lock", "Задать PIN и включить блокировку")) { showSetPin() }, buttonParams())
        }
        root.addView(actionButton(tr("Back", "Назад")) { finish() }, buttonParams())
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
            addView(root, android.widget.ScrollView.LayoutParams(-1, -2))
        }
        setContentView(scroll)
    }

    private fun buttonParams() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    private fun actionButton(label: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(palette.primary)
            cornerRadius = dp(28).toFloat()
        }
        isClickable = true
        isFocusable = true
        val detail = when {
            label.contains("PIN", true) || label.contains("PIN-код", true) ->
                tr("Set a private 4–6 digit code. InkWave stores a salted PIN hash, not the PIN itself.", "Задайте личный PIN-код из 4–6 цифр. InkWave хранит хеш с солью, а не сам PIN.")
            label.contains("Change", true) || label.contains("Изменить", true) ->
                tr("Verify your current PIN before choosing a replacement.", "Перед заменой подтвердите текущий PIN-код.")
            label.contains("Disable", true) || label.contains("Отключить", true) ->
                tr("Turn off the lock after confirming your current PIN.", "Отключите блокировку после подтверждения текущего PIN-кода.")
            else -> tr("Return to Settings.", "Вернуться в настройки.")
        }
        addView(TextView(this@AppLockSettingsActivity).apply {
            text = label
            textSize = 18f
            setTextColor(palette.text)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        addView(TextView(this@AppLockSettingsActivity).apply {
            text = detail
            textSize = 14f
            setTextColor(palette.text)
            alpha = 0.86f
            setPadding(0, dp(5), 0, 0)
        })
        setOnClickListener { action() }
    }
    private fun pinField(hintText: String) = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        filters = arrayOf(InputFilter.LengthFilter(6))
        setSingleLine(true)
    }

    private fun showSetPin() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        val first = pinField(tr("New 4–6 digit PIN", "Новый PIN из 4–6 цифр"))
        val second = pinField(tr("Confirm PIN", "Повторите PIN"))
        layout.addView(first, LinearLayout.LayoutParams(-1, dp(54)))
        layout.addView(second, LinearLayout.LayoutParams(-1, dp(54)))
        val dialog = AlertDialog.Builder(this)
            .setTitle(tr("Set App Lock PIN", "Задать PIN блокировки"))
            .setView(layout).setNegativeButton(tr("Cancel", "Отмена"), null)
            .setPositiveButton(tr("Enable", "Включить"), null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val a = first.text?.toString().orEmpty()
                val b = second.text?.toString().orEmpty()
                if (a.length !in 4..6 || a.any { !it.isDigit() }) first.error = tr("Use 4 to 6 digits", "Используйте от 4 до 6 цифр")
                else if (a != b) second.error = tr("PINs do not match", "PIN-коды не совпадают")
                else {
                    AppLockPrefs.setPin(this, a)
                    (application as InkWaveApplication).unlockSession()
                    dialog.dismiss()
                    Toast.makeText(this, tr("App Lock enabled", "Блокировка включена"), Toast.LENGTH_SHORT).show()
                    render()
                }
            }
        }
        dialog.show()
    }

    private fun verifyCurrent(action: () -> Unit) {
        val input = pinField(tr("Current PIN", "Текущий PIN"))
        AlertDialog.Builder(this).setTitle(tr("Confirm it's you", "Подтвердите, что это вы"))
            .setView(input).setNegativeButton(tr("Cancel", "Отмена"), null)
            .setPositiveButton(tr("Continue", "Продолжить")) { _, _ ->
                if (AppLockPrefs.verify(this, input.text?.toString().orEmpty())) action()
                else Toast.makeText(this, tr("Incorrect PIN", "Неверный PIN"), Toast.LENGTH_SHORT).show()
            }.show()
    }
}
