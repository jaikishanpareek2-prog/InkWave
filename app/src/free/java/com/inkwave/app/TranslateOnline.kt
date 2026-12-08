package com.inkwave.app

/** The free version has no internet permission, so translation is off. Reading text on the phone still works. */
object TranslateOnline {
    const val available = false
    const val ENGINE_PUBLIC = 0
    const val ENGINE_OWN = 1
    const val ENGINE_OFFLINE = 2
    const val ENGINE_GOOGLE = 3
    fun translate(text: String, from: String, to: String, engine: Int, server: String, key: String): TranslateLogic.Reply =
        TranslateLogic.Reply(null, TranslateLogic.Reply.NETWORK)
}
