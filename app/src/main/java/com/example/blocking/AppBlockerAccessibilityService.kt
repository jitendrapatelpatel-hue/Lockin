package com.example.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.FocusMode

class AppBlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedKey: String = ""
    private var lastBlockedAtMs: Long = 0L
    private var lastContentScanMs: Long = 0L
    private var lastSafeSearchUrl: String = ""
    private var lastSafeSearchAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (BlockConfigStore.isProtectionEnabled(this)) {
            AppBlockerService.start(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!BlockConfigStore.isProtectionEnabled(this)) return

        val now = SystemClock.elapsedRealtime()

        // 1. Direct App Block Check (handles split-screen/floating windows too when window state changes)
        val appDecision = BlockConfigStore.evaluateBlock(this, pkg)
        if (appDecision.blocked) {
            triggerBlock(pkg, appDecision, bounceHome = true)
            return
        }

        // Throttle heavy node scans during rapid scrolling
        val isStateChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (!isStateChange && now - lastContentScanMs < CONTENT_SCAN_INTERVAL_MS) return
        lastContentScanMs = now

        val mode = BlockConfigStore.getActiveMode(this)
        val root = rootInActiveWindow ?: return

        try {
            // 2. Split-screen / floating window anti-bypass check for Strict Mode
            if (BlockConfigStore.isSplitScreenBlockEnabled(this) && mode == FocusMode.STRICT && BlockConfigStore.isSessionActive(this)) {
                if (hasBlockedSplitWindow()) {
                    triggerBlock(
                        "split_screen_$pkg",
                        BlockDecision(
                            blocked = true,
                            packageName = pkg,
                            appName = "Split-Screen / Floating Window",
                            modeName = mode.displayName,
                            reason = "Split-screen and floating windows are blocked during Strict focus.",
                            sessionActive = true,
                        ),
                        bounceHome = true,
                    )
                    return
                }
            }

            // 3. Reels, Shorts & Spotlight Blocking + YouTube Study Mode
            val shortDecision = checkReelsShortsAndYouTube(pkg, mode, root)
            if (shortDecision != null) {
                triggerBlock("${pkg}_content", shortDecision, bounceHome = false)
                return
            }

            // 4. Google SafeSearch Filter & 18+ Website Blocker
            if (pkg in BlockConfigStore.BROWSER_PACKAGES) {
                val url = extractBrowserUrl(pkg, root)
                if (!url.isNullOrBlank()) {
                    val webDecision = BlockConfigStore.evaluateWebsite(this, url)
                    if (webDecision.blocked) {
                        triggerBlock("web_${webDecision.packageName}", webDecision, bounceHome = false)
                    } else if (BlockConfigStore.isGoogleSafeSearchEnabled(this)) {
                        val safeUrl = AdultContentBlocker.withGoogleSafeSearchEnforced(url)
                        if (safeUrl != null && (safeUrl != lastSafeSearchUrl || now - lastSafeSearchAtMs > SAFE_SEARCH_COOLDOWN_MS)) {
                            lastSafeSearchUrl = safeUrl
                            lastSafeSearchAtMs = now
                            val safeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                                setPackage(pkg)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            runCatching { startActivity(safeIntent) }
                        }
                    }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun hasBlockedSplitWindow(): Boolean {
        val winList = windows ?: return false
        for (w in winList) {
            if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val isFloating = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                w.isInPictureInPictureMode
            } else {
                false
            }
            val wPkg = w.root?.packageName?.toString()
            if (!wPkg.isNullOrBlank() && wPkg != packageName) {
                if (isFloating && BlockConfigStore.evaluateBlock(this, wPkg).blocked) {
                    return true
                }
            }
        }
        return false
    }

    private fun checkReelsShortsAndYouTube(
        pkg: String,
        mode: FocusMode,
        root: AccessibilityNodeInfo,
    ): BlockDecision? {
        val blockShorts = BlockConfigStore.isBlockReelsShortsEnabled(this)

        when (pkg) {
            BlockConfigStore.INSTAGRAM_PACKAGE -> {
                if (blockShorts && hasNodeMatchingViewIdOrText(
                        root,
                        viewIdFragments = listOf("clips_viewer", "reel_viewer", "clips_swipe"),
                        exactTexts = setOf("Reels"),
                    )
                ) {
                    return BlockDecision(
                        blocked = true,
                        packageName = pkg,
                        appName = "Instagram Reels",
                        modeName = mode.displayName,
                        reason = "Reels & Shorts blocker prevented opening Instagram Reels.",
                    )
                }
            }

            BlockConfigStore.SNAPCHAT_PACKAGE -> {
                if (blockShorts && hasNodeMatchingViewIdOrText(
                        root,
                        viewIdFragments = listOf("spotlight"),
                        exactTexts = setOf("Spotlight"),
                    )
                ) {
                    return BlockDecision(
                        blocked = true,
                        packageName = pkg,
                        appName = "Snapchat Spotlight",
                        modeName = mode.displayName,
                        reason = "Reels & Shorts blocker prevented opening Snapchat Spotlight.",
                    )
                }
            }

            BlockConfigStore.FACEBOOK_PACKAGE -> {
                if (blockShorts && hasNodeMatchingViewIdOrText(
                        root,
                        viewIdFragments = listOf("reels_viewer", "fb_reels"),
                        exactTexts = setOf("Reels"),
                    )
                ) {
                    return BlockDecision(
                        blocked = true,
                        packageName = pkg,
                        appName = "Facebook Reels",
                        modeName = mode.displayName,
                        reason = "Reels & Shorts blocker prevented opening Facebook Reels.",
                    )
                }
            }

            BlockConfigStore.YOUTUBE_PACKAGE -> {
                if (!blockShorts) return null

                // CRITICAL: Never block YouTube when an ad is playing (fixes ad glitch!)
                if (isYouTubeAdPlaying(root)) return null

                // ONLY block YouTube Shorts — normal YouTube videos are NEVER blocked
                val isShortsScreen = hasNodeMatchingViewIdOrText(
                    root,
                    viewIdFragments = listOf(
                        "reel_watch_fragment",
                        "reel_player",
                        "shorts_player",
                        "shorts_container",
                        "reel_recycler",
                    ),
                    exactTexts = setOf("Shorts"),
                )
                if (isShortsScreen) {
                    return BlockDecision(
                        blocked = true,
                        packageName = pkg,
                        appName = "YouTube Shorts",
                        modeName = mode.displayName,
                        reason = "YouTube Shorts are blocked. Normal videos & ads play freely.",
                    )
                }
            }
        }
        return null
    }

    /**
     * Detects active YouTube video/in-stream ads so ad playback never triggers a false block.
     */
    private fun isYouTubeAdPlaying(root: AccessibilityNodeInfo): Boolean {
        val adViewIds = listOf(
            "ad_progress_text",
            "ad_countdown",
            "skip_ad_button",
            "modern_skip_ad_button",
            "ad_badge",
            "player_learn_more_button",
            "instream_ad",
            "ad_cta",
            "ad_overlay",
            "companion_ad",
            "sponsored_badge",
            "ad_disclosure",
        )
        val adTextHints = listOf(
            "skip ad",
            "skip",
            "sponsored",
            "ad ·",
            "ad 1 of",
            "ad 2 of",
            "visit advertiser",
            "learn more",
            "my ad center",
        )
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 70) {
            val node = queue.removeFirst()
            visited++
            val vid = node.viewIdResourceName?.lowercase()
            if (vid != null && adViewIds.any { vid.contains(it) }) {
                return true
            }
            val txt = node.text?.toString()?.trim()?.lowercase()
            if (!txt.isNullOrEmpty() && txt.length <= 40 && adTextHints.any { txt == it || txt.startsWith(it) }) {
                return true
            }
            val cd = node.contentDescription?.toString()?.trim()?.lowercase()
            if (!cd.isNullOrEmpty() && cd.length <= 40 && adTextHints.any { cd == it || cd.startsWith(it) }) {
                return true
            }
            val count = node.childCount.coerceAtMost(10)
            for (i in 0 until count) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun extractBrowserUrl(pkg: String, root: AccessibilityNodeInfo): String? {
        val candidateIds = when (pkg) {
            "com.android.chrome", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser" ->
                listOf("$pkg:id/url_bar", "$pkg:id/search_box_text")
            "org.mozilla.firefox" ->
                listOf("$pkg:id/mozac_browser_toolbar_url_view", "$pkg:id/url_bar_title")
            "com.sec.android.app.sbrowser" ->
                listOf("$pkg:id/location_bar_edit_text")
            else -> listOf("$pkg:id/url_bar")
        }
        for (id in candidateIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            val txt = nodes?.firstOrNull()?.text?.toString()
            if (!txt.isNullOrBlank() && txt.contains('.')) return txt
        }
        return null
    }

    private fun hasNodeMatchingViewIdOrText(
        root: AccessibilityNodeInfo,
        viewIdFragments: List<String>,
        exactTexts: Set<String>,
    ): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 40) {
            val node = queue.removeFirst()
            visited++
            val vid = node.viewIdResourceName?.lowercase()
            if (vid != null && viewIdFragments.any { vid.contains(it) }) {
                return true
            }
            if (exactTexts.isNotEmpty()) {
                val txt = node.text?.toString()?.trim()
                if (txt != null && txt in exactTexts && node.isSelected) {
                    return true
                }
            }
            val count = node.childCount.coerceAtMost(8)
            for (i in 0 until count) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun collectSampleText(root: AccessibilityNodeInfo, maxNodes: Int): String {
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            val t = node.text?.toString()
            if (!t.isNullOrBlank() && t.length <= 160) {
                sb.append(' ').append(t)
            }
            val cd = node.contentDescription?.toString()
            if (!cd.isNullOrBlank() && cd.length <= 160) {
                sb.append(' ').append(cd)
            }
            val count = node.childCount.coerceAtMost(14)
            for (i in 0 until count) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return sb.toString()
    }

    private fun triggerBlock(key: String, decision: BlockDecision, bounceHome: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (key == lastBlockedKey && now - lastBlockedAtMs < BLOCK_COOLDOWN_MS) return
        lastBlockedKey = key
        lastBlockedAtMs = now

        if (bounceHome) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

        val shieldIntent = Intent(this, BlockedOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BlockedOverlayActivity.EXTRA_APP_NAME, decision.appName)
            putExtra(BlockedOverlayActivity.EXTRA_MODE_NAME, decision.modeName)
            putExtra(BlockedOverlayActivity.EXTRA_REASON, decision.reason)
            putExtra(BlockedOverlayActivity.EXTRA_USED_MIN, decision.usedMinutes)
            putExtra(BlockedOverlayActivity.EXTRA_CAP_MIN, decision.capMinutes)
            putExtra(BlockedOverlayActivity.EXTRA_SESSION_ACTIVE, decision.sessionActive)
        }
        runCatching { startActivity(shieldIntent) }
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val BLOCK_COOLDOWN_MS = 1_500L
        private const val CONTENT_SCAN_INTERVAL_MS = 600L
        private const val SAFE_SEARCH_COOLDOWN_MS = 3_000L
    }
}
