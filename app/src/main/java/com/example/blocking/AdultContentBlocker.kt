package com.example.blocking

/**
 * Comprehensive on-device 18+ / NSFW adult content blocker.
 * Matches known adult domains, adult TLDs, and safe word-boundary URL patterns
 * without false-positives on normal websites (e.g. essex, middlesex, assistant, cocktail, classic).
 */
object AdultContentBlocker {

    private val ADULT_TLDS = setOf(
        ".xxx", ".porn", ".sex", ".adult", ".cams", ".webcam", ".sexy", ".nsfw",
        ".hentai", ".erotica", ".tube",
    )

    private val STRICT_ADULT_TLDS = ADULT_TLDS - ".tube"

    val ADULT_DOMAINS: Set<String> = setOf(
        // Major adult tube sites & networks
        "pornhub.com", "pornhub.org", "pornhub.net", "pornhubselect.com",
        "xvideos.com", "xvideos2.com", "xvideos3.com", "xv-ru.com",
        "xnxx.com", "xnxx.tv", "xnxx2.com", "xnxx3.com",
        "xhamster.com", "xhamster.desi", "xhamster.one", "xhamster19.com", "xhaccess.com", "xhopen.com",
        "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "spankbang.party",
        "eporner.com", "beeg.com", "tnaflix.com", "txxx.com", "hqporner.com",
        "motherless.com", "youjizz.com", "jizzbunker.com", "nuvid.com", "drtuber.com",
        "porn.com", "porntrex.com", "pornone.com", "porndig.com", "pornhd.com",
        "porn300.com", "porngo.com", "pornhat.com", "pornktube.com", "pornmate.com",
        "pornrabbit.com", "porntube.com", "pornzog.com", "gotporn.com", "fuq.com",
        "gotporn.com", "anyporn.com", "alphaporno.com", "alotporn.com", "4tube.com",
        "fapello.com", "fapdu.com", "fapvid.com", "vporn.com", "sunporno.com",
        "slutload.com", "empflix.com", "extremetube.com", "keezmovies.com", "mofosex.com",
        "moviefap.com", "sxyprn.com", "sxyprn.net", "daftsex.com", "yespornplease.com",
        "iceporn.com", "ok.xxx", "upornia.com", "hclips.com", "hdporn.net",
        "tubegalore.com", "ixxx.com", "alohatube.com", "xxxbunker.com", "xxxvideos.com",
        "bravotube.net", "cliphunter.com", "definebabe.com", "erome.com", "erothots.co",
        "fux.com", "hellporno.com", "hdzog.com", "javhd.com", "javmost.com",
        "jav777.cc", "missav.com", "jable.tv", "supjav.com", "njav.tv",
        "netflav.com", "123av.com", "avple.tv", "avgle.com", "hpjav.tv",
        "desiporn.tube", "desitales2.com", "antarvasna.com", "antarvasnaphotos.com",
        "fsiblog.com", "kamababa.com", "indianpornvideos.com", "massagexxx.com",
        "brazzers.com", "brazzersnetwork.com", "bangbros.com", "realitykings.com",
        "naughtyamerica.com", "mofos.com", "fakehub.com", "digitalplayground.com",
        "twistys.com", "babes.com", "evilangel.com", "kink.com", "blacked.com",
        "tushy.com", "vixen.com", "deeper.com", "slayed.com", "teamskeet.com",
        "mylf.com", "nuru.com", "julesjordan.com", "adulttime.com", "puretaboo.com",
        "nubiles.net", "nubilefilms.com", "metart.com", "playboy.com", "penthouse.com",
        "hustler.com", "vivid.com", "wicked.com", "fleshlight.com", "bellesa.co",
        "porndude.com", "theporndude.com", "xbabe.com", "xxxtik.com", "xfree.com",
        "rule34.xxx", "rule34.paheal.net", "e621.net", "gelbooru.com", "danbooru.donmai.us",
        "sankakucomplex.com", "nhentai.net", "nhentai.to", "hentaihaven.xxx",
        "hanime.tv", "hentai.tv", "hentaicity.com", "hentaifoundry.com", "luscious.net",
        "multporn.net", "hitomi.la", "exhentai.org", "e-hentai.org", "tsumino.com",
        "imhentai.xxx", "asmhentai.com", "simply-hentai.com", "fakku.net", "doujins.com",
        "pururin.to", "allporncomic.com", "8muses.com", "hdporncomics.com", "porncomics.com",
        "readporncomics.com", "joymii.com", "x-art.com", "femjoy.com", "hegre.com",
        "watchmygf.me", "camwhores.tv", "camwhoresbay.com", "recurbate.com",
        // Cam / live adult sites
        "chaturbate.com", "stripchat.com", "bongacams.com", "livejasmin.com",
        "camsoda.com", "cam4.com", "myfreecams.com", "flirt4free.com", "imlive.com",
        "streamate.com", "xlovecam.com", "camster.com", "dirtyroulette.com",
        "flingster.com", "jerkmate.com", "skyprivate.com", "sexier.com",
        // Subscription / NSFW creator platforms
        "onlyfans.com", "fansly.com", "manyvids.com", "clips4sale.com",
        "iwantclips.com", "loyalfans.com", "justfor.fans", "admireme.vip",
        "fancentro.com", "avn.com", "modelhub.com", "sexlikereal.com",
        // Adult dating / hookup / escort
        "adultfriendfinder.com", "ashleymadison.com", "fling.com", "benaughty.com",
        "alt.com", "fetlife.com", "sex.com", "escort.com", "skipthegames.com",
        "leolist.cc", "tryst.link", "eros.com", "cityvibe.com", "listcrawler.eu",
        // NSFW imageboards / erotica / stories
        "literotica.com", "asstr.org", "mcstories.com", "sexstories.com",
        "nifty.org", "imagefap.com", "imgsrc.ru", "coomer.su", "coomer.party",
        "kemono.su", "kemono.party", "bunkr.si", "bunkr.is", "simpcity.su",
        "thothub.to", "thothub.lol", "thothub.ch", "leakedmodels.com",
        "redgifs.com", "gifporntube.com", "scrolller.com", "nsfw.xxx",
        "pornpics.com", "picazor.com", "pichunter.com", "babepedia.com",
        "iafd.com", "boobpedia.com", "indexxx.com", "freeones.com",
        "pornzilla.com", "sextubes.com", "pornmd.com", "tblop.com",
        "pornhits.com", "porntop.com", "pornforce.com", "pervertslut.com",
        "youx.xxx", "xozilla.com", "zbporn.com", "veporn.com", "vxxx.com",
        "tubev.sex", "uporn.com", "tubesafari.com", "faphouse.com",
        "xxxfiles.com", "fapnado.com", "pornhoarder.tv", "fullporner.com",
        "pornovideoshub.com", "watchporn.to", "pandamovies.pw", "xxxscenes.net",
        "desibp.com", "indianxxx.tv", "hindixxx.com", "bhabhixxx.com",
        "sexvid.xxx", "sexu.com", "sextvx.com", "xxnx.com", "xnx.com",
        "xxxdan.com", "xxxfollow.com", "pornfuror.com", "megaporn.com",
        "pornhubpremium.com", "porndish.com", "beeg.porn", "eporner.vip",
        "spankwire.com", "sluttyred.com", "gfycat-nsfw.com",
    )

    // Safe word-boundary patterns that catch uncategorized adult sites while avoiding benign words
    private val ADULT_HOST_REGEX = Regex(
        """(?:^|[.\-_/\s])(porn|porno|pornhub|xvideos|xnxx|xhamster|redtube|youporn|hentai|nsfw|xxx|nudes?|erotica|erotic|blowjob|handjob|milf|bdsm|camgirl|camwhore|chaturbate|stripchat|bongacams|onlyfans|fansly|rule34|nhentai|hanime|brazzers|bangbros|redgifs|fap|jizz|cumshot|creampie|deepthroat|dildo|escort|sexchat|sexcam|sexvideo|sextape|sexpics|adultvideo|livejasmin|spankbang|eporner|antarvasna|kamababa|desiporn)(?:$|[.\-_/\s])""",
        RegexOption.IGNORE_CASE,
    )

    private val ADULT_PATH_REGEX = Regex(
        """(?:/|[?&=_])(porn|porno|hentai|nsfw|xxx|xvideos|xnxx|xhamster|redtube|youporn|blowjob|handjob|creampie|cumshot|onlyfans|fansly|chaturbate|stripchat|rule34|nhentai|nude[s_\-]|naked|erotica|sex[_\-]?video|sex[_\-]?tape|18\+|adult[_\-]?only)(?:/|[?&=_]|$)""",
        RegexOption.IGNORE_CASE,
    )

    private val ADULT_SEARCH_QUERY_REGEX = Regex(
        """\b(porn|porno|pornhub|xvideos|xnxx|xhamster|redtube|youporn|hentai|nsfw|xxx|nudes?|erotica|erotic|blowjob|handjob|milf|bdsm|camgirl|camwhore|chaturbate|stripchat|bongacams|onlyfans|fansly|rule34|nhentai|hanime|brazzers|bangbros|redgifs|fap|cumshot|creampie|deepthroat|dildo|escort|sexchat|sexcam|sex\s*video|sex\s*tape|sex\s*pics|naked\s*girls?|adult\s*video|blue\s*film|desi\s*sex|indian\s*sex|bhabhi\s*sex|antarvasna|kamababa|desiporn|18\+\s*video|18\+\s*web|hot\s*sex|boobs?|pussy|dick|vagina|penis\s*pic)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SAFE_ALLOWLIST_HOSTS = setOf(
        "wikipedia.org", "en.wikipedia.org", "khanacademy.org", "coursera.org",
        "edx.org", "github.com", "stackoverflow.com", "scholar.google.com",
        "google.com", "docs.google.com", "drive.google.com", "notion.so",
        "youtube.com", "youtu.be", "m.youtube.com", "developer.android.com",
        "brilliant.org", "ncert.nic.in", "britannica.com", "medium.com",
        "quora.com", "wolframalpha.com", "desmos.com", "leetcode.com",
        "geeksforgeeks.org", "w3schools.com", "mdn.io", "mozilla.org",
        "bbc.com", "nytimes.com", "nature.com", "sciencedirect.com",
        "arxiv.org", "pubmed.ncbi.nlm.nih.gov", "who.int", "cdc.gov",
        "reddit.com", "instagram.com", "facebook.com", "twitter.com", "x.com",
    )

    private fun normalizeHost(raw: String): String {
        val cleaned = raw.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("m.")
        return cleaned.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    }

    fun isGoogleSearchUrl(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase()
        val host = normalizeHost(lower)
        val isGoogleHost = host == "google.com" ||
            host.endsWith(".google.com") ||
            Regex("""^(?:[a-z0-9-]+\.)?google\.[a-z.]{2,6}$""").matches(host)
        return isGoogleHost && (lower.contains("/search?") || lower.contains("/search&") || lower.endsWith("/search"))
    }

    /**
     * Returns the Google Search URL with SafeSearch (`safe=active`) enforced,
     * or null if it's not a Google Search URL or SafeSearch is already active.
     */
    fun withGoogleSafeSearchEnforced(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!isGoogleSearchUrl(trimmed)) return null
        val lower = trimmed.lowercase()
        if (lower.contains("safe=active")) return null

        val withScheme = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }

        return when {
            Regex("""([?&])safe=[^&#]*""", RegexOption.IGNORE_CASE).containsMatchIn(withScheme) ->
                withScheme.replace(Regex("""([?&])safe=[^&#]*""", RegexOption.IGNORE_CASE), "$1safe=active")
            withScheme.contains('?') ->
                withScheme.substringBefore('#') + "&safe=active" +
                    if (withScheme.contains('#')) "#" + withScheme.substringAfter('#') else ""
            else -> "$withScheme?safe=active"
        }
    }

    private fun extractSearchQuery(rawUrl: String): String? {
        val qIdx = rawUrl.indexOf('?')
        if (qIdx == -1) return null
        val queryString = rawUrl.substring(qIdx + 1).substringBefore('#')
        for (pair in queryString.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq).lowercase()
            if (key == "q" || key == "p" || key == "query" || key == "search_query") {
                val rawVal = pair.substring(eq + 1)
                return runCatching { java.net.URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            }
        }
        return null
    }

    private fun isSearchEngineHost(host: String): Boolean =
        host.contains("google.") ||
            host == "bing.com" || host.endsWith(".bing.com") ||
            host == "duckduckgo.com" || host.endsWith(".duckduckgo.com") ||
            host == "search.yahoo.com" || host.endsWith(".search.yahoo.com") ||
            host == "yandex.com" || host.endsWith(".yandex.com")

    /**
     * Returns a non-null matched label if the URL, search query, or host is 18+/adult content, or null if safe.
     */
    fun matchAdultContent(rawUrl: String, enforceSafeSearch: Boolean = true): String? {
        val lowerUrl = rawUrl.trim().lowercase()
        if (lowerUrl.isBlank()) return null

        val host = normalizeHost(lowerUrl)
        if (host.isBlank() || !host.contains('.')) return null

        // Check Google / Bing / DuckDuckGo / Yahoo search queries with SafeSearch filters
        if (isSearchEngineHost(host)) {
            if (enforceSafeSearch && (lowerUrl.contains("safe=off") || lowerUrl.contains("safesearch=off"))) {
                return "SafeSearch Disabled"
            }
            val decodedQuery = extractSearchQuery(rawUrl)
            if (!decodedQuery.isNullOrBlank() && ADULT_SEARCH_QUERY_REGEX.containsMatchIn(decodedQuery)) {
                return "Google SafeSearch 18+ Filter"
            }
            if (ADULT_PATH_REGEX.containsMatchIn(lowerUrl)) {
                return "18+ Search Blocked"
            }
            return null
        }

        // Explicit safe study/general hosts never trigger keyword false positives
        if (SAFE_ALLOWLIST_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return null
        }

        // 1. Exact or subdomain match against comprehensive curated adult domain list
        val domainHit = ADULT_DOMAINS.firstOrNull { d -> host == d || host.endsWith(".$d") }
        if (domainHit != null) return domainHit

        // 2. Adult-only TLDs
        if (STRICT_ADULT_TLDS.any { host.endsWith(it) }) return host

        // 3. Regex match on hostname (catches mirrors, clones, typosquats, new sites)
        if (ADULT_HOST_REGEX.containsMatchIn(host)) return host

        // 4. Regex match on URL path/query
        if (ADULT_PATH_REGEX.containsMatchIn(lowerUrl)) return host

        return null
    }
}
