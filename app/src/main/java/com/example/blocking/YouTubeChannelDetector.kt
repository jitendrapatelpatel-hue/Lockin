package com.example.blocking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class StudyChannelEntry(
    val displayName: String,
    val sourceUrl: String = "",
    val aliases: List<String> = emptyList(),
) {
    /** All normalized lowercase tokens & stripped alphanumeric slugs for reliable matching. */
    fun matchKeys(): Set<String> {
        val out = LinkedHashSet<String>()
        fun addKey(raw: String) {
            val cleaned = raw.trim().lowercase()
            if (cleaned.length >= 2) {
                out.add(cleaned)
                out.add(cleaned.removePrefix("@"))
            }
            val alnum = cleaned.replace(Regex("[^a-z0-9]"), "")
            if (alnum.length >= 3) {
                out.add(alnum)
            }
        }
        addKey(displayName)
        // Also strip common YouTube suffix separators like "Physics Wallah - Alakh Pandey" -> "Physics Wallah"
        val base = displayName.substringBefore(" - ").substringBefore(" | ").substringBefore(" : ").trim()
        if (base.length >= 3 && base != displayName) addKey(base)
        aliases.forEach { addKey(it) }
        return out
    }
}

/**
 * Resolves any pasted YouTube channel link, video link, @handle, or name into a
 * StudyChannelEntry with all matching aliases so allowed channels are never blocked.
 * No Study vs Entertainment filtering is applied — every added link is allowed.
 */
object YouTubeChannelResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val metaRegexCache = mutableMapOf<String, Pattern>()

    fun normalizeYouTubeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.startsWith("youtube.com", ignoreCase = true) ||
            trimmed.startsWith("www.youtube.com", ignoreCase = true) ||
            trimmed.startsWith("m.youtube.com", ignoreCase = true) ||
            trimmed.startsWith("youtu.be", ignoreCase = true)
        ) {
            return "https://$trimmed"
        }
        if (trimmed.startsWith("@")) {
            return "https://www.youtube.com/${trimmed.substringBefore(' ').substringBefore('?')}"
        }
        return ""
    }

    fun extractSlugOrHandle(raw: String): List<String> {
        val out = mutableListOf<String>()
        val cleaned = raw.trim().removeSuffix("/")
        Regex("@([A-Za-z0-9._-]+)").find(cleaned)?.let { m ->
            val h = m.groupValues[1]
            out.add("@$h")
            out.add(h)
            val spaced = h.replace('_', ' ').replace('.', ' ').replace('-', ' ').trim()
            if (spaced.length >= 2) out.add(spaced)
        }
        val pathSeg = cleaned
            .removePrefix("https://")
            .removePrefix("http://")
            .substringAfter("/c/", "")
            .ifBlank { cleaned.substringAfter("/user/", "") }
            .ifBlank { cleaned.substringAfter("/channel/", "") }
            .substringBefore('/')
            .substringBefore('?')
        if (pathSeg.isNotBlank()) {
            out.add(pathSeg)
            val spaced = pathSeg.replace('_', ' ').replace('-', ' ').trim()
            if (spaced.length >= 2) out.add(spaced)
        }
        // For video URLs include the video ID hint too
        val watchId = Regex("[?&]v=([A-Za-z0-9_-]{6,15})").find(cleaned)?.groupValues?.get(1)
            ?: Regex("youtu\\.be/([A-Za-z0-9_-]{6,15})").find(cleaned)?.groupValues?.get(1)
        if (!watchId.isNullOrBlank()) {
            out.add(watchId)
        }
        return out.distinctBy { it.lowercase() }
    }

    fun fallbackDisplayName(raw: String): String {
        val trimmed = raw.trim().removeSuffix("/")
        val handleMatch = Regex("@([A-Za-z0-9._-]+)").find(trimmed)
        if (handleMatch != null) {
            return handleMatch.groupValues[1]
                .replace('_', ' ')
                .replace('.', ' ')
                .replace('-', ' ')
                .trim()
                .take(48)
        }
        val seg = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .substringAfter("/c/", "")
            .ifBlank { trimmed.substringAfter("/user/", "") }
            .ifBlank { trimmed.substringAfter("/channel/", "") }
            .substringBefore('/')
            .substringBefore('?')
        if (seg.isNotBlank()) {
            return seg.replace('_', ' ').replace('-', ' ').trim().take(48)
        }
        // Strip URL scheme/host if user pasted an unusual YouTube URL
        if (trimmed.contains("youtube.com", ignoreCase = true) || trimmed.contains("youtu.be", ignoreCase = true)) {
            val tail = trimmed.substringAfterLast('/').substringBefore('?').trim()
            if (tail.isNotBlank()) return tail.take(48)
        }
        return trimmed.take(48)
    }

    suspend fun resolve(rawInput: String): StudyChannelEntry = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        val url = normalizeYouTubeUrl(trimmed)
        val aliases = LinkedHashSet<String>()
        aliases.addAll(extractSlugOrHandle(trimmed))

        var resolvedName = ""
        if (url.isNotBlank() && (url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true))) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Safari/537.36")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val html = resp.body?.string()?.take(300_000).orEmpty()
                        val ogTitle = cleanHtml(extractMeta(html, "og:title"))
                            .replace(" - YouTube", "", ignoreCase = true)
                            .trim()
                        val pageTitle = cleanHtml(extractTag(html, "title"))
                            .replace(" - YouTube", "", ignoreCase = true)
                            .trim()
                        val authorName = cleanHtml(extractItemPropName(html)).trim()
                        val canonicalUrl = extractLinkHref(html, "canonical")
                        val vanityHandle = Regex("youtube\\.com/(@[A-Za-z0-9._-]+)").find(canonicalUrl)?.groupValues?.get(1)
                            ?: Regex("\"vanityChannelUrl\"\\s*:\\s*\"https?://www\\.youtube\\.com/(@[A-Za-z0-9._-]+)\"")
                                .find(html)?.groupValues?.get(1)
                        val jsonAuthor = Regex("\"ownerChannelName\"\\s*:\\s*\"([^\"]{2,80})\"")
                            .find(html)?.groupValues?.get(1)
                            ?: Regex("\"author\"\\s*:\\s*\"([^\"]{2,80})\"")
                                .find(html)?.groupValues?.get(1)

                        if (authorName.isNotBlank()) aliases.add(authorName)
                        if (!jsonAuthor.isNullOrBlank()) aliases.add(cleanHtml(jsonAuthor))
                        if (!vanityHandle.isNullOrBlank()) {
                            aliases.add(vanityHandle)
                            aliases.add(vanityHandle.removePrefix("@"))
                        }
                        if (ogTitle.isNotBlank()) aliases.add(ogTitle)
                        if (pageTitle.isNotBlank()) aliases.add(pageTitle)
                        if (canonicalUrl.isNotBlank()) aliases.addAll(extractSlugOrHandle(canonicalUrl))

                        val isVideoUrl = url.contains("/watch") || url.contains("youtu.be")
                        resolvedName = when {
                            isVideoUrl && !jsonAuthor.isNullOrBlank() -> cleanHtml(jsonAuthor)
                            isVideoUrl && authorName.isNotBlank() -> authorName
                            ogTitle.isNotBlank() -> ogTitle
                            !jsonAuthor.isNullOrBlank() -> cleanHtml(jsonAuthor)
                            authorName.isNotBlank() -> authorName
                            pageTitle.isNotBlank() -> pageTitle
                            else -> ""
                        }
                    }
                }
            }
        }

        val finalName = resolvedName
            .ifBlank { fallbackDisplayName(trimmed) }
            .ifBlank { trimmed }
            .take(56)
        aliases.add(finalName)
        if (!trimmed.startsWith("http", ignoreCase = true) && trimmed.length <= 56) {
            aliases.add(trimmed)
        }

        StudyChannelEntry(
            displayName = finalName,
            sourceUrl = url,
            aliases = aliases.map { it.trim() }.filter { it.length >= 2 }.distinctBy { it.lowercase() },
        )
    }

    private fun cleanHtml(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .trim()

    private fun extractMeta(html: String, key: String): String {
        val pattern = metaRegexCache.getOrPut(key) {
            Pattern.compile(
                "<meta\\s+(?:name|property)=[\"']${Pattern.quote(key)}[\"']\\s+content=[\"']([^\"']{1,300})[\"']",
                Pattern.CASE_INSENSITIVE,
            )
        }
        val m = pattern.matcher(html)
        if (m.find()) return m.group(1).orEmpty()
        val rev = Pattern.compile(
            "<meta\\s+content=[\"']([^\"']{1,300})[\"']\\s+(?:name|property)=[\"']${Pattern.quote(key)}[\"']",
            Pattern.CASE_INSENSITIVE,
        ).matcher(html)
        return if (rev.find()) rev.group(1).orEmpty() else ""
    }

    private fun extractTag(html: String, tag: String): String {
        val m = Pattern.compile("<$tag[^>]*>([^<]{1,200})</$tag>", Pattern.CASE_INSENSITIVE).matcher(html)
        return if (m.find()) m.group(1).orEmpty() else ""
    }

    private fun extractItemPropName(html: String): String {
        val m = Pattern.compile("itemprop=[\"']name[\"']\\s+content=[\"']([^\"']{2,120})[\"']", Pattern.CASE_INSENSITIVE)
            .matcher(html)
        return if (m.find()) m.group(1).orEmpty() else ""
    }

    private fun extractLinkHref(html: String, rel: String): String {
        val m = Pattern.compile("<link\\s+rel=[\"']$rel[\"']\\s+href=[\"']([^\"']{1,300})[\"']", Pattern.CASE_INSENSITIVE)
            .matcher(html)
        return if (m.find()) m.group(1).orEmpty() else ""
    }
}
