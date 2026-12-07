package com.inkwave.app

/** Rule based reading of receipt and business card text. Pure, so it can be tested without a phone. */
object DocFields {
    class Receipt(
        val merchant: String,
        val date: String,
        val total: Double?,
        val tax: Double?,
        val currency: String,
        val items: List<Pair<String, Double>>
    )

    class Card(
        val name: String,
        val company: String,
        val title: String,
        val phones: List<String>,
        val emails: List<String>,
        val sites: List<String>,
        val address: String
    )

    private val AMOUNT = Regex("""-?\d{1,3}(?:[ .,]\d{3})+[.,]\d{2}(?!\d)|-?\d+[.,]\d{2}(?!\d)""")
    private val TOTAL_KEY = Regex("""(?i)(grand\s*total|total|amount\s*due|balance\s*due|to\s*pay|итого|к\s*оплате|всего|сумма)""")
    private val SUB_KEY = Regex("""(?i)(sub\s*total|subtotal|промежуточ|без\s*ндс)""")
    private val TAX_KEY = Regex("""(?i)(\btax\b|\bvat\b|\bgst\b|ндс)""")
    private val SKIP_KEY = Regex("""(?i)(receipt|invoice|tel|phone|www\.|http|чек|касс|тел\b|инн|thank|спасибо|change|сдача|cash|card|налич|visa|master)""")

    /** "1 234,56", "1,234.56", "12.50" to a number. */
    fun parseAmount(raw: String): Double? {
        var s = raw.trim().replace(" ", "")
        val neg = s.startsWith("-")
        s = s.removePrefix("-")
        if (s.length < 3) return null
        val dec = s[s.length - 3]
        if (dec != '.' && dec != ',') return null
        val whole = s.substring(0, s.length - 3).replace(".", "").replace(",", "")
        val v = (whole + "." + s.substring(s.length - 2)).toDoubleOrNull() ?: return null
        return if (neg) -v else v
    }

    fun currencyOf(text: String): String {
        val t = text.uppercase()
        val codes = listOf("USD", "EUR", "GBP", "RUB", "JPY", "INR", "CNY", "CHF", "CAD", "AUD", "TRY", "UAH", "KZT", "PLN", "CZK", "SEK", "NOK", "DKK")
        for (c in codes) if (Regex("\\b$c\\b").containsMatchIn(t)) return c
        return when {
            text.contains('€') -> "EUR"
            text.contains('£') -> "GBP"
            text.contains('₽') || Regex("(?i)\\bруб").containsMatchIn(text) -> "RUB"
            text.contains('₹') -> "INR"
            text.contains('¥') -> "JPY"
            text.contains('₴') -> "UAH"
            text.contains('₸') -> "KZT"
            text.contains('$') -> "USD"
            else -> ""
        }
    }

    /** yyyy-MM-dd or "" when no date is found. */
    fun findDate(text: String): String {
        Regex("""\b(20\d{2})[-./](\d{1,2})[-./](\d{1,2})\b""").find(text)?.let {
            val y = it.groupValues[1]; val m = it.groupValues[2].toInt(); val d = it.groupValues[3].toInt()
            if (m in 1..12 && d in 1..31) return "%s-%02d-%02d".format(y, m, d)
        }
        Regex("""\b(\d{1,2})[-./](\d{1,2})[-./](\d{4}|\d{2})\b""").find(text)?.let {
            val d = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt()
            var y = it.groupValues[3]
            if (y.length == 2) y = "20$y"
            if (m in 1..12 && d in 1..31) return "%s-%02d-%02d".format(y, m, d)
        }
        return ""
    }

    private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    private fun letters(s: String) = s.count { it.isLetter() }

    fun parseReceipt(text: String): Receipt {
        val ls = lines(text)
        val merchant = ls.firstOrNull { letters(it) >= 3 && letters(it) * 2 >= it.length && !SKIP_KEY.containsMatchIn(it) }.orEmpty()
        var total: Double? = null
        var tax: Double? = null
        val items = ArrayList<Pair<String, Double>>()
        val all = ArrayList<Double>()
        for (l in ls) {
            val a = AMOUNT.findAll(l).mapNotNull { parseAmount(it.value) }.toList()
            if (a.isEmpty()) continue
            all.addAll(a)
            val last = a.last()
            when {
                SUB_KEY.containsMatchIn(l) -> {}
                TAX_KEY.containsMatchIn(l) -> if (tax == null) tax = last
                TOTAL_KEY.containsMatchIn(l) -> if (total == null || last >= total!!) total = last
                SKIP_KEY.containsMatchIn(l) -> {}
                else -> {
                    val name = AMOUNT.replace(l, "").replace(Regex("""[\s:x*×]+$"""), "").trim()
                    if (letters(name) >= 2 && last > 0) items.add(name to last)
                }
            }
        }
        if (total == null && all.isNotEmpty()) total = all.max()
        return Receipt(merchant, findDate(text), total, tax, currencyOf(text), items)
    }

    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val SITE = Regex("""(?i)\b(?:https?://)?(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|net|org|io|co|ru|de|uk|app|dev|info|biz|eu|us|in|me|ai|shop|store)(?:/\S*)?\b""")
    private val PHONE = Regex("""(?<![\d])\+?\d[\d\s().-]{5,}\d""")
    private val TITLE_KEY = Regex("""(?i)(ceo|cto|cfo|coo|founder|director|manager|engineer|developer|designer|consultant|president|partner|owner|head of|lead|specialist|architect|директор|менеджер|инженер|основатель|руководитель|разработчик|дизайнер|консультант|специалист|владелец|партнёр|партнер)""")
    private val COMPANY_KEY = Regex("""(?i)(\bltd\b|\bllc\b|\binc\b|\bgmbh\b|\bcorp\b|\bco\.|\bcompany\b|\bgroup\b|\bstudio\b|\bagency\b|ооо|\bао\b|\bзао\b|\bип\b|компани|группа|студия)""")
    private val ADDR_KEY = Regex("""(?i)(\bstreet\b|\bst\.|\bave\b|\bavenue\b|\broad\b|\brd\.|\bblvd\b|\bfloor\b|\bsuite\b|\bул\.|улица|\bпр\.|проспект|\bд\.|\bофис\b|\bг\.)""")

    fun parseCard(text: String): Card {
        val ls = lines(text)
        val emails = ArrayList<String>()
        val sites = ArrayList<String>()
        val phones = ArrayList<String>()
        val rest = ArrayList<String>()
        for (l in ls) {
            var left = l
            for (m in EMAIL.findAll(l)) { emails.add(m.value); left = left.replace(m.value, " ") }
            for (m in SITE.findAll(left)) { sites.add(m.value); left = left.replace(m.value, " ") }
            for (m in PHONE.findAll(left)) {
                val digits = m.value.count { it.isDigit() }
                if (digits in 7..15) { phones.add(m.value.trim()); left = left.replace(m.value, " ") }
            }
            val cleaned = left.replace(Regex("""(?i)\b(tel|phone|mobile|mob|cell|fax|email|e-mail|web|т|тел|моб|почта|сайт)\b[.:]?"""), " ").replace(Regex("""\s+"""), " ").trim(' ', ',', ';', ':', '|', '-')
            if (cleaned.isNotEmpty() && letters(cleaned) + cleaned.count { it.isDigit() } >= 3) rest.add(cleaned)
        }
        var title = ""; var company = ""; var address = ""; var name = ""
        val left = ArrayList<String>()
        for (l in rest) {
            when {
                title.isEmpty() && TITLE_KEY.containsMatchIn(l) -> title = l
                company.isEmpty() && COMPANY_KEY.containsMatchIn(l) -> company = l
                address.isEmpty() && (ADDR_KEY.containsMatchIn(l) || (l.any { it.isDigit() } && l.contains(','))) -> address = l
                else -> left.add(l)
            }
        }
        val nameRx = Regex("""^\p{Lu}[\p{L}'’.-]+(?:\s+\p{Lu}[\p{L}'’.-]+){1,2}$""")
        name = left.firstOrNull { nameRx.matches(it) && it.none { c -> c.isDigit() } }.orEmpty()
        if (company.isEmpty()) company = left.firstOrNull { it != name && letters(it) >= 2 }.orEmpty()
        return Card(name, company, title, phones.distinct(), emails.distinct(), sites.distinct(), address)
    }

    fun receiptCsv(r: Receipt): String {
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("Merchant,Date,Item,Amount,Currency\n")
        for ((n, a) in r.items) sb.append(q(r.merchant)).append(',').append(r.date).append(',').append(q(n)).append(',').append("%.2f".format(java.util.Locale.US, a)).append(',').append(r.currency).append('\n')
        if (r.tax != null) sb.append(q(r.merchant)).append(',').append(r.date).append(",Tax,").append("%.2f".format(java.util.Locale.US, r.tax)).append(',').append(r.currency).append('\n')
        if (r.total != null) sb.append(q(r.merchant)).append(',').append(r.date).append(",Total,").append("%.2f".format(java.util.Locale.US, r.total)).append(',').append(r.currency).append('\n')
        return sb.toString()
    }
}
