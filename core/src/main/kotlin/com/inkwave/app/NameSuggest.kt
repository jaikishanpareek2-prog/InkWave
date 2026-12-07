package com.inkwave.app

/** Rule based naming and tagging of a scan from its first page text. Pure, so it is tested without a phone. */
object NameSuggest {
    enum class Kind { RECEIPT, INVOICE, CONTRACT, STATEMENT, ID, CERT, TICKET, OTHER }

    class Result(val kind: Kind, val name: String, val tag: String?)

    private class Rule(val kind: Kind, val strong: List<String>, val weak: List<String>)

    private val RULES = listOf(
        Rule(Kind.RECEIPT, listOf("receipt", "cashier", "чек", "кассир"), listOf("total", "subtotal", "vat", "tax", "change", "cash", "итого", "ндс", "сдача", "касса")),
        Rule(Kind.INVOICE, listOf("invoice", "bill to", "счёт на оплату", "счет на оплату", "счёт-фактура", "счет-фактура", "накладная"), listOf("due date", "amount due", "payment terms", "qty", "итого", "к оплате", "поставщик")),
        Rule(Kind.CONTRACT, listOf("agreement", "contract", "договор", "соглашение"), listOf("hereby", "parties", "terms and conditions", "signed", "стороны", "подпись", "настоящий")),
        Rule(Kind.STATEMENT, listOf("account statement", "statement of account", "выписка"), listOf("balance", "iban", "debit", "credit", "баланс", "остаток", "списание")),
        Rule(Kind.ID, listOf("passport", "identity card", "driver licen", "паспорт", "удостоверение личности", "водительское"), listOf("date of birth", "nationality", "expires", "дата рождения", "гражданство")),
        Rule(Kind.CERT, listOf("certificate", "certify", "сертификат", "свидетельство", "диплом"), listOf("awarded", "completion", "issued", "выдан", "удостоверяем")),
        Rule(Kind.TICKET, listOf("boarding pass", "посадочный", "e-ticket", "билет"), listOf("seat", "gate", "flight", "departure", "рейс", "место", "отправление"))
    )

    fun kindOf(text: String): Kind {
        val t = text.lowercase()
        var best = Kind.OTHER
        var bestScore = 1
        for (r in RULES) {
            var s = 0
            for (k in r.strong) if (t.contains(k)) s += 2
            for (k in r.weak) if (t.contains(k)) s += 1
            if (s > bestScore) { best = r.kind; bestScore = s }
        }
        return best
    }

    fun label(k: Kind, ru: Boolean): String = when (k) {
        Kind.RECEIPT -> if (ru) "Чек" else "Receipt"
        Kind.INVOICE -> if (ru) "Счёт" else "Invoice"
        Kind.CONTRACT -> if (ru) "Договор" else "Contract"
        Kind.STATEMENT -> if (ru) "Выписка" else "Statement"
        Kind.ID -> if (ru) "Удостоверение" else "ID document"
        Kind.CERT -> if (ru) "Сертификат" else "Certificate"
        Kind.TICKET -> if (ru) "Билет" else "Ticket"
        Kind.OTHER -> ""
    }

    fun tag(k: Kind, ru: Boolean): String? = when (k) {
        Kind.RECEIPT -> if (ru) "чеки" else "receipts"
        Kind.INVOICE -> if (ru) "счета" else "invoices"
        Kind.CONTRACT -> if (ru) "договоры" else "contracts"
        Kind.STATEMENT -> if (ru) "выписки" else "statements"
        Kind.ID -> if (ru) "удостоверения" else "ids"
        Kind.CERT -> if (ru) "сертификаты" else "certificates"
        Kind.TICKET -> if (ru) "билеты" else "tickets"
        Kind.OTHER -> null
    }

    private fun cap(s: String): String = if (s.length > 60) s.substring(0, 60).trimEnd() else s

    /** [today] is yyyy-MM-dd. Returns null when the text gives nothing useful to name by. */
    fun suggest(text: String, ru: Boolean, today: String): Result? {
        val kind = kindOf(text)
        if (kind == Kind.OTHER) {
            val title = TitleGuess.titleFrom(text) ?: return null
            return Result(kind, cap("$title · $today"), null)
        }
        val lab = label(kind, ru)
        val tg = tag(kind, ru)
        if (kind == Kind.RECEIPT || kind == Kind.INVOICE) {
            val r = DocFields.parseReceipt(text)
            val date = r.date.ifEmpty { today }
            val who = r.merchant.trim().trim('.', ',', ':', '-', '*', '#')
            val body = if (who.isNotEmpty()) "$lab $who" else lab
            return Result(kind, cap("$body · $date"), tg)
        }
        return Result(kind, cap("$lab · $today"), tg)
    }
}
