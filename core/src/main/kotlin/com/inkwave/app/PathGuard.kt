package com.inkwave.app

import java.io.File

/** True only when [f] is a real path strictly inside [base]; a sibling that shares the name prefix does not count. */
object PathGuard {
    fun inside(base: File, f: File): Boolean = try {
        f.canonicalPath.startsWith(base.canonicalPath + File.separator)
    } catch (e: Exception) {
        false
    }
}
