package com.example.steps.core.common

import co.touchlab.kermit.Logger

/** App-wide logger. Never log user content (task titles, dump text, steps). */
object Log {
    fun tag(tag: String): Logger = Logger.withTag(tag)
}
