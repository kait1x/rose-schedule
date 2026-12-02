package ru.shadechat.roseschedule

import java.net.URI

/** Keep credentials, invitations and other sensitive values out of the stored service URL. */
internal fun sharedHomeworkAddress(input: String): String? {
    val address = input.trim()
    if (address.length !in 1..512 || '\\' in address) return null
    val uri = runCatching { URI(address) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
        (uri.port != -1 && uri.port !in 1..65535)
    ) return null
    // In addition to malformed ports, reject an empty explicit port (example.org:).
    if (uri.rawAuthority.endsWith(':')) return null
    return "https:" + uri.toASCIIString().substringAfter(':')
}
