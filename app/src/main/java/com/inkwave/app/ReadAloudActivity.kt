package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Read aloud: the phone's own voice reads a PDF, scan, photo or text file sentence by sentence, with the sentence
 * shown, speed, language, a sleep timer, and saving the reading as a WAV audio file. No limits, no internet needed.
 */
class ReadAloudActivity : ComponentActivity() {
    private var state by mutableStateOf(0) // 0 loading, 1 ready, 2 no text, 3 locked, 4 failed
    private var busy by mutableStateOf<String?>(null)
    private var sentences by mutableStateOf<List<String>>(emptyList())
    private var cur by mutableStateOf(0)
    private var playing by mutableStateOf(false)
    private var rateIdx by mutableStateOf(1)
    private var lang by mutableStateOf("auto")
    private var sleepMin by mutableStateOf(0)
    private var note by mutableStateOf("")
    private var voiceMissing by mutableStateOf(false)
    private var cutNote by mutableStateOf(false)
    private var scanned by mutableStateOf(false)
    private var savedName by mutableStateOf("")
    private var job: JobCancel? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var applied: String? = null
    private var baseName = "document"
    private val handler = Handler(Looper.getMainLooper())
    private val sleepTask = Runnable { sleepMin = 0; pause() }

    @Volatile private var audioLatch: CountDownLatch? = null
    @Volatile private var audioFailed = false

    private val audioSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-wav")) { u ->
        if (u != null) saveAudio(u)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        tts = TextToSpeech(applicationContext) { status ->
            runOnUiThread {
                ttsReady = status == TextToSpeech.SUCCESS
                if (!ttsReady) { note = tr("This phone has no text to speech voice. Install one in the phone's settings.", "На этом телефоне нет голоса для чтения вслух. Установите его в настройках телефона."); voiceMissing = true }
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                if (id.startsWith("a")) { audioLatch?.countDown(); return }
                runOnUiThread { if (playing && id == "s$cur") { cur++; speakCurrent() } }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val id = utteranceId ?: return
                if (id.startsWith("a")) { audioFailed = true; audioLatch?.countDown(); return }
                runOnUiThread { playing = false; note = tr("The voice could not read this sentence.", "Голос не смог прочитать это предложение.") }
            }
        })
        val u = intent.data
        if (u == null) state = 4 else load(u)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy != null) job?.cancel() else finish() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m) { job?.cancel(); busy = null }
            }
        }
    }

    override fun onStop() {
        pause()
        super.onStop()
    }

    override fun onDestroy() {
        job?.cancel()
        handler.removeCallbacks(sleepTask)
        try { tts?.stop(); tts?.shutdown() } catch (e: Throwable) { Diag.handle(e) }
        super.onDestroy()
    }

    private fun load(u: Uri) {
        val cancel = JobCancel()
        job = cancel
        busy = tr("Reading the text…", "Читаю текст…")
        Thread {
            baseName = DocText.displayName(this, u)
            val r = DocText.read(this, u, cancel, { m -> runOnUiThread { if (busy != null) busy = m } })
            val list = if (r.state == 1) ReadAloudLogic.sentences(r.text) else emptyList()
            runOnUiThread {
                if (cancel.cancelled || r.state == -1) { if (state == 0) finish(); return@runOnUiThread }
                busy = null
                sentences = list
                cutNote = r.cut
                scanned = r.scanned
                state = if (r.state == 1 && list.isEmpty()) 2 else r.state
            }
        }.start()
    }

    private fun localeFor(text: String): Locale =
        if (lang != "auto") Locale(lang) else if (TranslateLogic.cyrillicShare(text) > 0.3f) Locale("ru") else Locale("en")

    /** Sets the voice language for [text]. False (with a message) when the phone has no voice for it. */
    private fun applyLanguage(text: String): Boolean {
        val t = tts ?: return false
        val loc = localeFor(text)
        if (applied == loc.language) return true
        val r = t.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            note = tr("This phone has no voice for " + (TranslateLogic.lang(loc.language)?.en ?: loc.language) + ". Install one in the phone's text to speech settings.", "На этом телефоне нет голоса для языка: " + (TranslateLogic.lang(loc.language)?.ru ?: loc.language) + ". Установите его в настройках речи телефона.")
            voiceMissing = true
            return false
        }
        applied = loc.language
        voiceMissing = false
        return true
    }

    private fun speakCurrent() {
        val t = tts ?: return
        if (cur >= sentences.size) {
            playing = false
            cur = 0
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            Toast.makeText(this, tr("Finished", "Готово"), Toast.LENGTH_SHORT).show()
            return
        }
        if (!ttsReady) return
        if (!applyLanguage(sentences[cur])) { playing = false; return }
        t.setSpeechRate(ReadAloudLogic.RATES[rateIdx])
        t.speak(sentences[cur], TextToSpeech.QUEUE_FLUSH, null, "s$cur")
    }

    private fun play() {
        if (sentences.isEmpty() || busy != null) return
        note = ""
        playing = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        speakCurrent()
    }

    private fun pause() {
        if (!playing) return
        playing = false
        try { tts?.stop() } catch (e: Throwable) { Diag.handle(e) }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun jump(i: Int) {
        if (sentences.isEmpty()) return
        cur = i.coerceIn(0, sentences.size - 1)
        if (playing) speakCurrent()
    }

    private fun setSleep(m: Int) {
        sleepMin = m
        handler.removeCallbacks(sleepTask)
        if (m > 0) handler.postDelayed(sleepTask, m * 60_000L)
    }

    private fun voiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (e: Exception) {
            try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } catch (x: Exception) { }
        }
    }

    private fun saveAudio(u: Uri) {
        val t = tts ?: return
        if (!ttsReady || sentences.isEmpty() || busy != null) return
        pause()
        val from = cur
        val list = sentences
        val rate = ReadAloudLogic.RATES[rateIdx]
        val cancel = JobCancel()
        job = cancel
        busy = tr("Saving audio… 0 / ${list.size - from}", "Сохраняю звук… 0 / ${list.size - from}")
        Thread {
            var result = 0 // 0 ok, 1 failed, 2 no voice, 3 no space
            val temp = TempFiles.fresh(cacheDir, "ra_audio", ".wav")
            val part = TempFiles.fresh(cacheDir, "ra_part", ".wav")
            try {
                var fmt: ReadAloudLogic.WavFmt? = null
                var dataLen = 0L
                var chars = 0L
                val totalChars = list.subList(from, list.size).sumOf { it.length.toLong() }
                RandomAccessFile(temp, "rw").use { out ->
                    out.write(ByteArray(44))
                    runOnUiThread { applied = null }
                    var voiceOk = true
                    for (i in from until list.size) {
                        cancel.check()
                        if (i == from) {
                            val loc = localeFor(list[i])
                            val lr = t.setLanguage(loc)
                            if (lr == TextToSpeech.LANG_MISSING_DATA || lr == TextToSpeech.LANG_NOT_SUPPORTED) { voiceOk = false; break }
                            t.setSpeechRate(rate)
                        }
                        audioFailed = false
                        val latch = CountDownLatch(1)
                        audioLatch = latch
                        TempFiles.delete(part)
                        val rc = t.synthesizeToFile(list[i], null, part, "a$i")
                        if (rc != TextToSpeech.SUCCESS) { result = 1; break }
                        if (!latch.await(90, TimeUnit.SECONDS) || audioFailed) { result = 1; break }
                        val bytes = part.readBytes()
                        val info = ReadAloudLogic.parseWav(bytes)
                        if (info == null) { result = 1; break }
                        if (fmt == null) fmt = info.fmt
                        out.write(bytes, info.dataOffset, info.dataLen)
                        dataLen += info.dataLen
                        chars += list[i].length
                        if (i == from) {
                            val est = dataLen.toDouble() / maxOf(chars, 1L) * totalChars
                            val free = StatFs(cacheDir.absolutePath).availableBytes
                            if (est * 1.15 > free) { result = 3; break }
                        }
                        val d = i - from + 1
                        runOnUiThread { if (busy != null) busy = tr("Saving audio… $d / ${list.size - from}", "Сохраняю звук… $d / ${list.size - from}") }
                    }
                    if (!voiceOk) result = 2
                    val f = fmt
                    if (result == 0 && f != null) {
                        out.seek(0)
                        out.write(ReadAloudLogic.wavHeader(f, dataLen))
                    } else if (result == 0) result = 1
                }
                if (result == 0) {
                    contentResolver.openOutputStream(u)?.use { o -> temp.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("no output")
                }
            } catch (e: JobCancelled) {
                result = -1
                try { t.stop() } catch (x: Throwable) { Diag.handle(x) }
            } catch (e: Throwable) { Diag.handle(e);
                result = 1
            } finally {
                audioLatch = null
                TempFiles.delete(temp)
                TempFiles.delete(part)
            }
            val res = result
            runOnUiThread {
                if (cancel.cancelled || res == -1) return@runOnUiThread
                busy = null
                when (res) {
                    0 -> savedName = baseName
                    2 -> { voiceMissing = true; note = tr("This phone has no voice for this language. Install one in the phone's text to speech settings.", "На этом телефоне нет голоса для этого языка. Установите его в настройках речи телефона.") }
                    3 -> note = tr("Not enough free space on the phone for this audio.", "Не хватает места на телефоне для этого звука.")
                    else -> note = tr("The audio could not be saved.", "Не удалось сохранить звук.")
                }
                if (res == 0) Toast.makeText(this, tr("Audio saved", "Звук сохранён"), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            ScTopBar(tr("Read aloud", "Чтение вслух")) { if (busy == null) finish() }
            when (state) {
                1 -> Reader()
                2 -> Message(tr("No text was found. For a photo or a scan, try a sharper picture with good light.", "Текст не найден. Для фото или скана попробуйте более чёткий снимок при хорошем свете."))
                3 -> Message(tr("This PDF has a password. Remove it with Unlock first.", "Этот PDF закрыт паролем. Сначала сними пароль через Разблокировать."))
                4 -> Message(tr("This file could not be read.", "Не удалось прочитать этот файл."))
                else -> Box(Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Message(t: String) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            InkText(t, size = 16, color = Ink.colors.subtle, align = TextAlign.Center)
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.ColumnScope.Reader() {
        val c = Ink.colors
        val listState = rememberLazyListState()
        LaunchedEffect(cur) { if (cur in sentences.indices) listState.animateScrollToItem(maxOf(cur - 1, 0)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(sentences) { i, s ->
                Box(
                    Modifier.fillMaxWidth().background(if (i == cur) c.primary.copy(alpha = 0.22f) else c.bg, Ink.shapes.chip)
                        .scTap { jump(i) }.padding(horizontal = 12.dp, vertical = 10.dp)
                ) { InkText(s, size = 16, color = if (i == cur) c.text else c.subtle) }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
            if (note.isNotEmpty()) InkText(note, size = 13, color = c.error, modifier = Modifier.padding(bottom = 6.dp))
            if (voiceMissing) Row(Modifier.padding(bottom = 6.dp)) { ScChip(tr("Voice settings", "Настройки речи")) { voiceSettings() } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScChip(tr("Back", "Назад")) { jump(cur - 1) }
                Box(Modifier.weight(1f)) {
                    InkButton(if (playing) tr("Pause", "Пауза") else tr("Play", "Читать"), { if (playing) pause() else play() }, Modifier.fillMaxWidth())
                }
                ScChip(tr("Forward", "Вперёд")) { jump(cur + 1) }
            }
            InkText(tr("Sentence ${cur + 1} of ${sentences.size}", "Предложение ${cur + 1} из ${sentences.size}"), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            InkText(tr("Speed", "Скорость"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, r) in ReadAloudLogic.RATES.withIndex()) ScChip(r.toString().removeSuffix(".0") + "x", selected = rateIdx == k) { rateIdx = k; if (playing) speakCurrent() }
            }
            InkText(tr("Voice language", "Язык голоса"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Auto", "Авто"), selected = lang == "auto") { lang = "auto"; applied = null; if (playing) speakCurrent() }
                for (l in TranslateLogic.LANGS) ScChip(tr(l.en, l.ru), selected = lang == l.code) { lang = l.code; applied = null; if (playing) speakCurrent() }
            }
            InkText(tr("Sleep timer", "Таймер сна"), size = 13, weight = androidx.compose.ui.text.font.FontWeight.Bold, color = c.subtle, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Off", "Выкл"), selected = sleepMin == 0) { setSleep(0) }
                for (m in intArrayOf(10, 20, 30, 60)) ScChip(tr("$m min", "$m мин"), selected = sleepMin == m) { setSleep(m) }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScChip(tr("Save as audio (WAV)", "Сохранить звук (WAV)")) {
                    if (busy == null) audioSaver.launch(baseName.replace(Regex("[^A-Za-z0-9А-Яа-яЁё]+"), "_").trim('_').ifBlank { "document" } + ".wav")
                }
            }
            InkText(tr("The audio starts at the highlighted sentence and uses the voice and speed above. It needs free space on the phone.", "Звук начинается с выделенного предложения и использует голос и скорость выше. Нужно свободное место на телефоне."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            if (scanned) InkText(tr("Scans are read on your phone as English and Russian, so mistakes can be spoken.", "Сканы читаются на телефоне как английский и русский, ошибки чтения могут быть озвучены."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            if (cutNote) InkText(tr("The document is long, so only the first part is read.", "Документ длинный, читается только первая часть."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            InkText(tr("Reading pauses when you leave this screen. Tap a sentence to start from it.", "Чтение останавливается, когда вы уходите с экрана. Нажмите на предложение, чтобы читать с него."), size = 12, color = c.subtle, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri) {
            val i = Intent(a, ReadAloudActivity::class.java)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
