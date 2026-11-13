package app.hopcrumb.platform

/** `mailto:` URI (RFC 6068) with percent-encoded subject and body; used by both platforms' [ExternalActions.email]. */
internal fun mailtoUri(to: String, subject: String, body: String): String = buildString {
    append("mailto:").append(percentEncode(to, keep = "@"))
    val params = buildList {
        if (subject.isNotEmpty()) add("subject=" + percentEncode(subject))
        if (body.isNotEmpty()) add("body=" + percentEncode(body))
    }
    if (params.isNotEmpty()) append('?').append(params.joinToString("&"))
}

/** UTF-8 percent-encoding of everything except RFC 3986 unreserved characters and [keep]. */
internal fun percentEncode(value: String, keep: String = ""): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = (byte.toInt() and 0xFF).toChar()
        if (c.isLetterOrDigit() && c.code < 0x80 || c in "-._~" || c in keep) {
            append(c)
        } else {
            append('%').append(HEX[(byte.toInt() shr 4) and 0xF]).append(HEX[byte.toInt() and 0xF])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
