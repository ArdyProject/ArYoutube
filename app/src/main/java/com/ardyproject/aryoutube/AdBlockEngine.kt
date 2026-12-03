package com.ardyproject.aryoutube

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlockEngine {

    private val blockedHosts = setOf(
        "doubleclick.net",
        "googleadservices.com",
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "adservice.google.com",
        "static.doubleclick.net",
        "m.doubleclick.net",
        "mediavisor.doubleclick.net",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "s0.2mdn.net",
        "ad.youtube.com",
        "ads.youtube.com",
        "googleads.g.doubleclick.net",
        "www.googleadservices.com",
        "tpc.googlesyndication.com",
        "pagead.l.doubleclick.net",
        "adclick.g.doubleclick.net",
        "ade.googlesyndication.com",
        "fundingchoicesmessages.google.com",
        "www.google.com" // only when path is ad-related (checked below)
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/get_midroll_",
        "/ad_data_204",
        "/pcs/activeview",
        "/generate_204?ad",
        "/pagead/adview",
        "/pagead/conversion",
        "/youtubei/v1/player/ad_break",
        "/youtubei/v1/log_event",
        "adformat=",
        "adunit",
        "/ad_break",
        "get_midroll_info",
        "/api/stats/qoe?adformat"
    )

    fun isAdRequest(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val full = uri.toString().lowercase()
        val path = (uri.path ?: "").lowercase()

        // Never block media / CDN / player infrastructure (black screen if blocked)
        if (host.endsWith("googlevideo.com") ||
            host.endsWith("ytimg.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("yt3.ggpht.com") ||
            host.endsWith("googleusercontent.com") ||
            host.contains("googlevideo") ||
            host.endsWith("gvt1.com") ||
            host.endsWith("wide-youtube.l.google.com") ||
            host.endsWith("jnn-pa.googleapis.com")
        ) {
            return false
        }

        // youtube.com / youtu.be: only block known ad paths
        if (host.endsWith("youtube.com") || host.endsWith("youtu.be") || host.endsWith("youtube-nocookie.com")) {
            if (blockedPathKeywords.any { full.contains(it) }) return true
            return false
        }

        // google.com only if clearly ad-related path
        if (host == "www.google.com" || host == "google.com") {
            return path.contains("/pagead") || path.contains("/aclk") || full.contains("adurl=")
        }

        if (blockedHosts.any { host == it || host.endsWith(".$it") }) {
            return true
        }
        if (blockedPathKeywords.any { full.contains(it) }) {
            return true
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    val INJECTION_SCRIPT: String = """
        (function() {
            if (window.__aryoutubeInjected) return;
            window.__aryoutubeInjected = true;

            const style = document.createElement('style');
            style.id = 'aryoutube-custom-skin';
            style.textContent = `
                ytm-mobile-topbar-renderer,
                header.mobile-topbar-header,
                ytm-pivot-bar-renderer,
                .mobile-topbar-header-content {
                    display: none !important;
                    height: 0 !important;
                }

                html, body, ytm-app, ytm-browse, ytm-watch {
                    background-color: #090B10 !important;
                    color: #F4F7FF !important;
                }

                ytm-app {
                    padding-top: 0 !important;
                    padding-bottom: 78px !important;
                }

                ytm-rich-item-renderer,
                ytm-video-with-context-renderer,
                ytm-compact-video-renderer {
                    background: #121622 !important;
                    border: 1px solid #1F273B !important;
                    border-radius: 16px !important;
                    margin: 8px 10px !important;
                    padding-bottom: 8px !important;
                    overflow: hidden !important;
                }

                ytm-thumbnail-cover,
                .video-thumbnail-img {
                    border-radius: 14px !important;
                }

                #player, #player-container-id, .html5-video-player {
                    background-color: #000000 !important;
                }

                /* ===== Sticky mini player (m.youtube watch page) ===== */
                ytm-watch #player-container-id,
                ytm-watch .player-container,
                ytm-watch ytm-player-container,
                #player-container-id.sticky-player,
                .player-container.sticky-player {
                    position: sticky !important;
                    top: 0 !important;
                    z-index: 9990 !important;
                    background: #000 !important;
                }

                /* When scrolled into mini mode */
                #player-container-id.ary-mini,
                .player-container.ary-mini {
                    position: fixed !important;
                    top: 0 !important;
                    left: 0 !important;
                    right: 0 !important;
                    width: 100% !important;
                    max-height: 28vh !important;
                    z-index: 9995 !important;
                    box-shadow: 0 4px 16px rgba(0,0,0,0.55) !important;
                }
                #player-container-id.ary-mini .html5-video-player,
                .player-container.ary-mini .html5-video-player,
                #player-container-id.ary-mini video,
                .player-container.ary-mini video {
                    max-height: 28vh !important;
                    width: 100% !important;
                    object-fit: contain !important;
                }
                /* Spacer so content tidak loncat di bawah mini player */
                #ary-sticky-spacer {
                    display: none;
                    width: 100%;
                    height: 0;
                }
                #ary-sticky-spacer.ary-active {
                    display: block;
                    height: 28vh;
                }

                /* ===== Ads: hide as many UI surfaces as possible ===== */
                ytm-ad-slot-renderer,
                ytd-ad-slot-renderer,
                ytm-promoted-sparkles-web-renderer,
                ytm-promoted-video-renderer,
                ytm-companion-ad-renderer,
                ytm-statement-banner-renderer,
                ytm-mealbar-promo-renderer,
                ytm-banner-promo-renderer,
                ytm-in-feed-ad-layout-renderer,
                ytm-ad-inline-playback-meta-block,
                ytm-promoted-sparkles-text-search-renderer,
                ytd-promoted-sparkles-web-renderer,
                ytd-in-feed-ad-layout-renderer,
                .ytp-ad-module,
                .ytp-ad-overlay-container,
                .ytp-ad-player-overlay,
                .ytp-ad-player-overlay-layout,
                .ytp-ad-image-overlay,
                .ytp-ad-text-overlay,
                .ytp-ad-progress,
                .ytp-ad-progress-list,
                .ad-showing .ytp-ad-text,
                .ytp-ad-skip-button-container,
                [ad-slot-id],
                [is-ad],
                ytm-paid-content-overlay-renderer,
                .ytp-paid-content-overlay,
                ytm-action-companion-ad-renderer {
                    display: none !important;
                    height: 0 !important;
                    max-height: 0 !important;
                    opacity: 0 !important;
                    pointer-events: none !important;
                    visibility: hidden !important;
                }
            `;
            (document.head || document.documentElement).appendChild(style);

            /* ---------- Sticky mini player logic ---------- */
            let miniActive = false;
            let spacer = null;

            function getPlayerContainer() {
                return document.querySelector('#player-container-id')
                    || document.querySelector('ytm-player-container')
                    || document.querySelector('.player-container')
                    || document.querySelector('#player');
            }

            function ensureSpacer(container) {
                if (!spacer) {
                    spacer = document.getElementById('ary-sticky-spacer');
                    if (!spacer) {
                        spacer = document.createElement('div');
                        spacer.id = 'ary-sticky-spacer';
                        if (container && container.parentNode) {
                            container.parentNode.insertBefore(spacer, container.nextSibling);
                        } else {
                            (document.body || document.documentElement).appendChild(spacer);
                        }
                    }
                }
                return spacer;
            }

            function setMini(on) {
                const container = getPlayerContainer();
                if (!container) return;
                const onWatch = /\\/watch/.test(location.pathname) || document.querySelector('ytm-watch');
                if (!onWatch) {
                    container.classList.remove('ary-mini', 'sticky-player');
                    if (spacer) spacer.classList.remove('ary-active');
                    miniActive = false;
                    return;
                }
                container.classList.add('sticky-player');
                if (on && !miniActive) {
                    container.classList.add('ary-mini');
                    ensureSpacer(container).classList.add('ary-active');
                    miniActive = true;
                    try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                } else if (!on && miniActive) {
                    container.classList.remove('ary-mini');
                    if (spacer) spacer.classList.remove('ary-active');
                    miniActive = false;
                    try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                }
            }

            function onScrollOrTouch() {
                const container = getPlayerContainer();
                if (!container) return;
                const onWatch = /\\/watch/.test(location.pathname) || document.querySelector('ytm-watch');
                if (!onWatch) {
                    setMini(false);
                    return;
                }
                // Threshold: setelah player hampir keluar viewport → mini
                const rect = container.getBoundingClientRect();
                // Jika user scroll turun dan top player sudah melewati ~40% tingginya
                const shouldMini = window.scrollY > Math.max(80, rect.height * 0.45) || rect.bottom < rect.height * 0.55;
                setMini(shouldMini);
            }

            window.addEventListener('scroll', onScrollOrTouch, { passive: true });
            window.addEventListener('touchmove', onScrollOrTouch, { passive: true });
            setInterval(onScrollOrTouch, 400);

            /* ---------- Ad cleaner + fast skip ---------- */
            let handlingAd = false;
            let lastSkipAt = 0;

            function cleanAdsAndSkip() {
                const adSelectors = [
                    'ytm-ad-slot-renderer',
                    'ytm-promoted-sparkles-web-renderer',
                    'ytm-promoted-video-renderer',
                    'ytm-companion-ad-renderer',
                    'ytm-mealbar-promo-renderer',
                    'ytm-in-feed-ad-layout-renderer',
                    'ytm-banner-promo-renderer',
                    'ytm-statement-banner-renderer',
                    'ytd-ad-slot-renderer',
                    'ytd-promoted-sparkles-web-renderer',
                    'ytd-in-feed-ad-layout-renderer',
                    '.ytp-ad-overlay-container',
                    '.ytp-ad-image-overlay',
                    '.ytp-ad-text-overlay',
                    'ytm-action-companion-ad-renderer'
                ];
                adSelectors.forEach(sel => {
                    document.querySelectorAll(sel).forEach(el => {
                        el.remove();
                        if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                    });
                });

                const now = Date.now();
                if (now - lastSkipAt >= 400) {
                    const skipButtons = document.querySelectorAll(
                        '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, .ytp-ad-skip-button-container button, button[aria-label*="Skip"], button[aria-label*="Lewati"], button[class*="skip"]'
                    );
                    if (skipButtons.length > 0) {
                        lastSkipAt = now;
                        skipButtons.forEach(btn => {
                            try {
                                btn.click();
                                if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                            } catch (e) {}
                        });
                    }
                }

                const player = document.querySelector('.html5-video-player');
                const video = document.querySelector('video.html5-main-video');
                if (player && video) {
                    const isAd = player.classList.contains('ad-showing')
                        || player.classList.contains('ad-interrupting')
                        || !!document.querySelector('.ytp-ad-player-overlay, .ytp-ad-module');
                    if (isAd) {
                        if (!handlingAd) {
                            handlingAd = true;
                            if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                        }
                        try {
                            if (!video.muted) video.muted = true;
                            if (video.playbackRate < 16) video.playbackRate = 16;
                            // Seek near end only when duration known and clearly an ad (< 60s typical)
                            if (isFinite(video.duration) && video.duration > 0 && video.duration <= 60) {
                                if (video.currentTime < video.duration - 0.3) {
                                    video.currentTime = Math.max(0, video.duration - 0.15);
                                }
                            }
                        } catch (e) {}
                    } else if (handlingAd) {
                        handlingAd = false;
                        try {
                            video.muted = false;
                            video.playbackRate = 1.0;
                        } catch (e) {}
                    }
                }
            }

            try {
                Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
                Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
                document.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);
            } catch (e) {}

            const observer = new MutationObserver(() => cleanAdsAndSkip());
            observer.observe(document.documentElement, { childList: true, subtree: true, attributes: false });
            setInterval(cleanAdsAndSkip, 450);

            // Re-run sticky + ads after SPA navigation
            let lastHref = location.href;
            setInterval(() => {
                if (location.href !== lastHref) {
                    lastHref = location.href;
                    miniActive = false;
                    setTimeout(() => {
                        cleanAdsAndSkip();
                        onScrollOrTouch();
                    }, 300);
                }
            }, 800);
        })();
    """.trimIndent()
}
