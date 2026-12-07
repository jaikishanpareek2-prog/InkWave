package com.inkwave.app

import java.io.File

/** The free version has no internet permission, so nothing can be downloaded. */
object PackFetch {
    const val available = false
    fun download(p: ModelPacks.Pack, tmp: File, progress: (Long) -> Unit, cancelled: () -> Boolean): Boolean = false
}
