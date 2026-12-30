package com.arb.listener.extractor

import java.security.MessageDigest

object NotificationFilter {

    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val COUNT_SUFFIX_REGEX = Regex("""\s*\(\d+\s*(?:messages?|pesan)\)\s*$""", RegexOption.IGNORE_CASE)

    private val SENSITIVE_FALLBACK_KEYWORDS = listOf(
        "otp", "otp code", "kode otp", "kode verifikasi", "kode rahasia", "verification code", "security code",
        "one-time password", "pin", "pin number", "pin code", "pin verification", "password", "token",
        "passcode", "pass phrase", "access code", "persetujuan", "approval","gagal","failed"
    )

    private val SUMMARY_PATTERNS = listOf(
        Regex("""^\d+\s+pesan(\s+baru)?(\s+dari\s+\d+\s+(chat|obrolan|percakapan|grup))?\.?$""", RegexOption.IGNORE_CASE),
        Regex("""^\d+\s+new\s+messages?(\s+from\s+\d+\s+(chats?|conversations?))?\.?$""", RegexOption.IGNORE_CASE),
        Regex("""^\d+\s+unread\s+messages?\.?$""", RegexOption.IGNORE_CASE),
        Regex("""^(memeriksa|mengecek)\s+pesan(\s+baru)?\.{0,3}$""", RegexOption.IGNORE_CASE),
        Regex("""^checking\s+for\s+new\s+messages?\.{0,3}$""", RegexOption.IGNORE_CASE)
    )

    /**
     * Mencegah salah deteksi: mengabaikan notifikasi milik aplikasi sendiri,
     * notifikasi ongoing (mis. musik/status bar), foreground service, dan group summary kosong.
     */
    fun shouldIgnoreByMetadata(
        sourcePackage: String,
        ownPackageName: String,
        isOngoing: Boolean,
        isGroupSummary: Boolean,
        isForegroundService: Boolean
    ): Boolean {
        if (sourcePackage.isBlank() || sourcePackage == ownPackageName) return true
        if (isOngoing || isGroupSummary || isForegroundService) return true
        return false
    }

    fun isSummaryText(body: String): Boolean {
        val normalized = body.trim()
        if (normalized.isEmpty()) return true
        return SUMMARY_PATTERNS.any { it.matches(normalized) }
    }

    fun containsSensitiveKeyword(
        title: String,
        body: String,
        keywords: List<String>
    ): Boolean {
        val combined = "$title\n$body"
        return (SENSITIVE_FALLBACK_KEYWORDS + keywords).any { rawKeyword ->
            val keyword = rawKeyword.trim()
            if (keyword.isEmpty()) return@any false
            val pattern = Regex(
                "(?<![A-Za-z0-9])${Regex.escape(keyword)}(?![A-Za-z0-9])",
                RegexOption.IGNORE_CASE
            )
            pattern.containsMatchIn(combined)
        }
    }

    /**
     * Hash deduplikasi berbasis exact packageName + judul bersih + body ternormalisasi
     * (mengabaikan postTime yang kadang berubah beberapa detik saat OS memperbarui notifikasi).
     */
    fun computeDedupHash(
        packageName: String,
        title: String,
        body: String
    ): String {
        val cleanPkg = packageName.trim().lowercase()
        val cleanTitle = COUNT_SUFFIX_REGEX.replace(title.trim(), "").replace(WHITESPACE_REGEX, " ").lowercase()
        val cleanBody = body.replace(WHITESPACE_REGEX, " ").trim().lowercase()
        return sha256("$cleanPkg\u0000$cleanTitle\u0000$cleanBody")
    }

    private fun sha256(payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }
}

class RecentHashCache(private val maxSize: Int = 512) {
    private val cache = LinkedHashMap<String, Long>(maxSize, 0.75f, true)

    @Synchronized
    fun isDuplicateOrAdd(
        hash: String,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = 90_000L
    ): Boolean {
        val lastSeen = cache[hash]
        if (lastSeen != null && (nowMillis - lastSeen) < windowMillis) {
            return true
        }
        cache[hash] = nowMillis
        if (cache.size > maxSize) {
            val eldestKey = cache.entries.iterator().next().key
            cache.remove(eldestKey)
        }
        return false
    }
}
