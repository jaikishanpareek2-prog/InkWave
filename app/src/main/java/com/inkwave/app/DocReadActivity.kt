package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Reads a receipt or a business card from a photo. Everything is read on the phone; only the optional currency rate uses the internet. */
class DocReadActivity : ComponentActivity() {
    private var busy by mutableStateOf<String?>(null)
    private var failed by mutableStateOf(false)
    private var card by mutableStateOf(false)
    private var russian by mutableStateOf(false)
    private var raw = ""
    private var loaded by mutableStateOf(false)
    private var uri: Uri? = null

    // receipt fields
    private var merchant by mutableStateOf("")
    private var date by mutableStateOf("")
    private var total by mutableStateOf("")
    private var tax by mutableStateOf("")
    private var cur by mutableStateOf("")
    private var items by mutableStateOf("")
    private var target by mutableStateOf("")
    private var converted by mutableStateOf("")
    // card fields
    private var name by mutableStateOf("")
    private var company by mutableStateOf("")
    private var title by mutableStateOf("")
    private var phones by mutableStateOf("")
    private var emails by mutableStateOf("")
    private var sites by mutableStateOf("")
    private var address by mutableStateOf("")

    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u ->
        if (u != null) {
            try {
                contentResolver.openOutputStream(u)?.use { it.write(csv().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, tr("Saved", "Сохранено"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, tr("Could not save", "Не удалось сохранить"), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        russian = java.util.Locale.getDefault().language == "ru"
        card = intent.getBooleanExtra("card", false)
        uri = intent.data
        val u = uri
        if (u == null) failed = true else read(u)
        setContent {
            InkWaveTheme(ThemeStore.load(LocalContext.current)) {
                InkSystemBars()
                BackHandler { if (busy == null) finish() }
                PageFrame { Screen() }
                val m = busy
                if (m != null) BusyDialog(m, null)
            }
        }
    }

    private fun read(u: Uri) {
        busy = tr("Reading the photo…", "Читаю фото…")
        val lang = if (russian) "rus" else "eng"
        Thread {
            var text = ""
            try {
                val bm = PhotoLoad.decode(this, u, 2200, 0)
                if (bm != null) text = OcrKit.readText(this, bm, lang, true)
            } catch (e: Throwable) { Diag.handle(e);
                text = ""
            }
            runOnUiThread {
                busy = null
                raw = text
                if (text.isBlank()) failed = true else { failed = false; fill() }
                loaded = true
            }
        }.start()
    }

    private fun fill() {
        if (card) {
            val c = DocFields.parseCard(raw)
            name = c.name; company = c.company; title = c.title
            phones = c.phones.joinToString("\n"); emails = c.emails.joinToString("\n"); sites = c.sites.joinToString("\n")
            address = c.address
        } else {
            val r = DocFields.parseReceipt(raw)
            merchant = r.merchant; date = r.date
            total = r.total?.let { "%.2f".format(java.util.Locale.US, it) }.orEmpty()
            tax = r.tax?.let { "%.2f".format(java.util.Locale.US, it) }.orEmpty()
            cur = r.currency
            items = r.items.joinToString("\n") { it.first + " " + "%.2f".format(java.util.Locale.US, it.second) }
        }
        converted = ""
    }

    private fun csv(): String {
        val items = items.lines().mapNotNull { l ->
            val m = Regex("""^(.*?)\s+(-?\d+\.\d{2})$""").find(l.trim()) ?: return@mapNotNull null
            m.groupValues[1] to m.groupValues[2].toDouble()
        }
        return DocFields.receiptCsv(DocFields.Receipt(merchant, date, total.toDoubleOrNull(), tax.toDoubleOrNull(), cur, items))
    }

    private fun text(): String =
        if (card) listOf(name, title, company, phones, emails, sites, address).filter { it.isNotBlank() }.joinToString("\n")
        else listOf(merchant, date, if (total.isNotBlank()) tr("Total", "Итого") + " " + total + " " + cur else "", items).filter { it.isNotBlank() }.joinToString("\n")

    private fun convert() {
        val from = cur
        val to = target
        val amount = total.toDoubleOrNull()
        if (amount == null || from.length != 3 || to.length != 3) {
            Toast.makeText(this, tr("Fill in the total and both currency codes (like EUR)", "Укажите сумму и оба кода валют (например EUR)"), Toast.LENGTH_LONG).show()
            return
        }
        busy = tr("Getting the rate…", "Получаю курс…")
        Thread {
            val r = Fx.rate(from, to)
            runOnUiThread {
                busy = null
                converted = if (r == null) tr("Could not get a rate. Check the internet and the codes.", "Не удалось получить курс. Проверьте интернет и коды.")
                else "%.2f %s  (1 %s = %s %s%s)".format(java.util.Locale.US, amount * r.value, to.uppercase(), from.uppercase(), r.value.toString(), to.uppercase(), if (r.date.isNotEmpty()) ", " + r.date else "")
            }
        }.start()
    }

    private fun addContact() {
        try {
            val i = Intent(ContactsContract.Intents.Insert.ACTION)
            i.type = ContactsContract.RawContacts.CONTENT_TYPE
            i.putExtra(ContactsContract.Intents.Insert.NAME, name)
            i.putExtra(ContactsContract.Intents.Insert.COMPANY, company)
            i.putExtra(ContactsContract.Intents.Insert.JOB_TITLE, title)
            phones.lines().firstOrNull { it.isNotBlank() }?.let { i.putExtra(ContactsContract.Intents.Insert.PHONE, it.trim()) }
            phones.lines().filter { it.isNotBlank() }.getOrNull(1)?.let { i.putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it.trim()) }
            emails.lines().firstOrNull { it.isNotBlank() }?.let { i.putExtra(ContactsContract.Intents.Insert.EMAIL, it.trim()) }
            if (address.isNotBlank()) i.putExtra(ContactsContract.Intents.Insert.POSTAL, address)
            if (sites.isNotBlank()) i.putExtra(ContactsContract.Intents.Insert.NOTES, sites)
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, tr("No contacts app found", "Приложение контактов не найдено"), Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun Field(label: String, value: String, onChange: (String) -> Unit, hint: String = label) {
        InkText(label, size = 13, color = Ink.colors.subtle, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        ScField(value, onChange, hint, Modifier.fillMaxWidth())
    }

    @Composable
    private fun Screen() {
        val c = Ink.colors
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding()) {
            ScTopBar(if (card) tr("Business card", "Визитка") else tr("Receipt", "Чек")) { finish() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip(tr("Receipt", "Чек"), selected = !card) { if (card) { card = false; if (loaded) fill() } }
                    ScChip(tr("Business card", "Визитка"), selected = card) { if (!card) { card = true; if (loaded) fill() } }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScChip("English", selected = !russian) { if (russian) { russian = false; uri?.let { read(it) } } }
                    ScChip("Русский", selected = russian) { if (!russian) { russian = true; uri?.let { read(it) } } }
                }
                if (failed) {
                    Spacer(Modifier.height(20.dp))
                    InkText(tr("I could not read any text. Try a sharper, well lit photo, or switch the language above.", "Текст прочитать не удалось. Попробуйте более чёткое фото при хорошем свете или смените язык выше."), size = 15, color = c.text)
                } else if (loaded) {
                    if (card) CardFields() else ReceiptFields()
                    Spacer(Modifier.height(14.dp))
                    InkText(tr("Check the fields. Reading is rule based and can miss things on messy photos.", "Проверьте поля. Чтение по правилам, на неровных фото возможны ошибки."), size = 12, color = c.subtle)
                    Spacer(Modifier.height(14.dp))
                    Actions()
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }

    @Composable
    private fun ReceiptFields() {
        Field(tr("Shop", "Магазин"), merchant, { merchant = it })
        Field(tr("Date (year-month-day)", "Дата (год-месяц-день)"), date, { date = it })
        Field(tr("Total", "Итого"), total, { total = it })
        Field(tr("Tax", "Налог"), tax, { tax = it })
        Field(tr("Currency (like EUR)", "Валюта (например EUR)"), cur, { cur = it.uppercase().take(3) })
        Field(tr("Items, one per line", "Позиции, по одной в строке"), items, { items = it })
        if (Fx.available) {
            Spacer(Modifier.height(14.dp))
            InkText(tr("Convert the total (uses the internet)", "Пересчитать сумму (нужен интернет)"), size = 13, color = Ink.colors.subtle)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ScField(target, { target = it.uppercase().take(3) }, tr("To, like USD", "В, например USD"), Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                ScChip(tr("Convert", "Пересчитать")) { convert() }
            }
            if (converted.isNotEmpty()) InkText(converted, size = 15, color = Ink.colors.text, modifier = Modifier.padding(top = 8.dp))
        }
    }

    @Composable
    private fun CardFields() {
        Field(tr("Name", "Имя"), name, { name = it })
        Field(tr("Job title", "Должность"), title, { title = it })
        Field(tr("Company", "Компания"), company, { company = it })
        Field(tr("Phones, one per line", "Телефоны, по одному в строке"), phones, { phones = it })
        Field(tr("Emails, one per line", "Почта, по одной в строке"), emails, { emails = it })
        Field(tr("Websites", "Сайты"), sites, { sites = it })
        Field(tr("Address", "Адрес"), address, { address = it })
    }

    @Composable
    private fun Actions() {
        val act = this
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (card) ScChip(tr("Add contact", "В контакты")) { addContact() }
            else ScChip(tr("Save CSV", "Сохранить CSV")) { saver.launch((merchant.ifBlank { "receipt" }).replace(Regex("[^A-Za-z0-9А-Яа-я]+"), "_") + ".csv") }
            ScChip(tr("Copy", "Копировать")) {
                val cm = act.getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("InkWave", text()))
                Toast.makeText(act, tr("Copied", "Скопировано"), Toast.LENGTH_SHORT).show()
            }
            ScChip(tr("Share", "Поделиться")) {
                try {
                    val i = Intent(Intent.ACTION_SEND)
                    i.type = "text/plain"
                    i.putExtra(Intent.EXTRA_TEXT, text())
                    act.startActivity(Intent.createChooser(i, tr("Share", "Поделиться")))
                } catch (e: Exception) {
                }
            }
        }
    }

    companion object {
        fun open(a: Activity, uri: Uri, card: Boolean) {
            val i = Intent(a, DocReadActivity::class.java)
            i.data = uri
            i.putExtra("card", card)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(i)
        }
    }
}
