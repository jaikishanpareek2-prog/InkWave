package com.inkwave.app

/** The free version has no internet permission, so the written summary of changes is off. */
object CompareOnline {
    const val available = false
    fun summarize(changes: String, ru: Boolean, server: String, key: String, model: String): TranslateLogic.Reply =
        TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
}
