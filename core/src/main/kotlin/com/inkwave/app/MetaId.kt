package com.inkwave.app

/** Recognises an ISBN or a DOI typed or pasted by the person. Pure logic. */
object MetaId {
    enum class Kind { DOI, ISBN }
    class Id(val kind: Kind, val value: String)

    private val DOI = Regex("""10\.\d{4,9}/\S+""")

    fun detect(input: String): Id? {
        val t = input.trim()
        if (t.isEmpty()) return null
        val d = DOI.find(t)
        if (d != null) return Id(Kind.DOI, d.value.trimEnd('.', ',', ';', ')'))
        val digits = t.replace("-", "").replace(" ", "").removePrefix("ISBN").removePrefix("isbn").removePrefix(":")
        if (isbn13(digits) || isbn10(digits)) return Id(Kind.ISBN, digits.uppercase())
        return null
    }

    fun isbn13(s: String): Boolean {
        if (s.length != 13 || !s.all { it.isDigit() }) return false
        var sum = 0
        for (i in 0 until 12) sum += (s[i] - '0') * (if (i % 2 == 0) 1 else 3)
        return (10 - sum % 10) % 10 == s[12] - '0'
    }

    fun isbn10(s: String): Boolean {
        if (s.length != 10) return false
        var sum = 0
        for (i in 0 until 9) {
            if (!s[i].isDigit()) return false
            sum += (s[i] - '0') * (10 - i)
        }
        val last = s[9]
        sum += if (last == 'X' || last == 'x') 10 else if (last.isDigit()) last - '0' else return false
        return sum % 11 == 0
    }
}
