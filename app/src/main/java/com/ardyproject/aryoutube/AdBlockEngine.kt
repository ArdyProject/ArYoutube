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
        "pagead2.googleadservices.com",
        "googleads4.g.doubleclick.net",
        "partnerad.l.doubleclick.net",
        "static.googleadsserving.cn"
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
        "adformat=",
        "adunit",
        "/ad_break",
        "get_midroll_info",
        "/api/stats/qoe?adformat",
        "/pcs/view",
        "/pagead/gen_204",
        "oad=1",
        "&ad_",
        "ctier=L"
    )

    fun isAdRequest(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val full = uri.toString().lowercase()
        val path = (uri.path ?: "").lowercase()

        // Never block media / CDN / player core
        if (host.endsWith("googlevideo.com") ||
            host.endsWith("ytimg.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("yt3.ggpht.com") ||
            host.endsWith("googleusercontent.com") ||
            host.contains("googlevideo") ||
            host.endsWith("gvt1.com") ||
            host.endsWith("wide-youtube.l.google.com") ||
            host.endsWith("jnn-pa.googleapis.com") ||
            host.endsWith("youtubei.googleapis.com")
        ) {
            return false
        }

        if (host.endsWith("youtube.com") || host.endsWith("youtu.be") || host.endsWith("youtube-nocookie.com")) {
            if (blockedPathKeywords.any { full.contains(it) }) return true
            return false
        }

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

    /**
     * Injected early. Goals:
     * 1) Strip ad payloads from player JSON (ytInitialPlayerResponse + fetch/XHR)
     * 2) Nuke ad DOM nodes
     * 3) Auto-skip / speed through any remaining pre-roll without breaking main video
     * 4) Keep sticky mini-player on scroll
     */
    val INJECTION_SCRIPT: String = """
        (function() {
            if (window.__aryoutubeInjected) return;
            window.__aryoutubeInjected = true;

            /* ===== 1. Strip ads from player JSON ===== */
            function stripAdsFromPlayer(obj) {
                if (!obj || typeof obj !== 'object') return obj;
                try {
                    if (obj.adPlacements) obj.adPlacements = [];
                    if (obj.playerAds) obj.playerAds = [];
                    if (obj.adSlots) obj.adSlots = [];
                    if (obj.adBreakHeartbeatParams) delete obj.adBreakHeartbeatParams;
                    if (obj.playbackTracking) {
                        delete obj.playbackTracking.videostatsExponentialRealtimeBaseUrl;
                    }
                    if (obj.playerConfig && obj.playerConfig.audioConfig) {
                        // keep audio config
                    }
                    // nested playerResponse
                    if (obj.playerResponse) stripAdsFromPlayer(obj.playerResponse);
                    if (obj.response && obj.response.playerResponse) stripAdsFromPlayer(obj.response.playerResponse);
                    // streamingData stays intact
                } catch (e) {}
                return obj;
            }

            function stripAdsFromText(text) {
                if (!text || typeof text !== 'string') return text;
                if (text.indexOf('adPlacements') === -1 && text.indexOf('playerAds') === -1) return text;
                try {
                    var data = JSON.parse(text);
                    stripAdsFromPlayer(data);
                    return JSON.stringify(data);
                } catch (e) {
                    // regex fallback for partial JSON
                    try {
                        text = text.replace(/"adPlacements"\s*:\s*\[[\s\S]*?\]/g, '"adPlacements":[]');
                        text = text.replace(/"playerAds"\s*:\s*\[[\s\S]*?\]/g, '"playerAds":[]');
                        text = text.replace(/"adSlots"\s*:\s*\[[\s\S]*?\]/g, '"adSlots":[]');
                    } catch (e2) {}
                    return text;
                }
            }

            // Wipe initial bootstrap data as soon as it appears
            function wipeInitial() {
                try {
                    if (window.ytInitialPlayerResponse) {
                        stripAdsFromPlayer(window.ytInitialPlayerResponse);
                    }
                    if (window.ytInitialData) {
                        // remove promoted / ad renderers from browse data if present
                        try {
                            var s = JSON.stringify(window.ytInitialData);
                            if (s.indexOf('adPlacements') !== -1 || s.indexOf('promoted') !== -1) {
                                s = s.replace(/"adPlacements"\s*:\s*\[[\s\S]*?\]/g, '"adPlacements":[]');
                                window.ytInitialData = JSON.parse(s);
                            }
                        } catch (e) {}
                    }
                } catch (e) {}
            }
            wipeInitial();
            var wipeTimer = setInterval(wipeInitial, 200);
            setTimeout(function() { clearInterval(wipeTimer); }, 8000);

            // Hook fetch
            try {
                var _fetch = window.fetch;
                window.fetch = function() {
                    var args = arguments;
                    var url = '';
                    try {
                        url = (typeof args[0] === 'string') ? args[0] : (args[0] && args[0].url) || '';
                    } catch (e) {}
                    return _fetch.apply(this, args).then(function(resp) {
                        var u = (url || resp.url || '').toLowerCase();
                        if (u.indexOf('/youtubei/') !== -1 || u.indexOf('player') !== -1) {
                            return resp.clone().text().then(function(t) {
                                var cleaned = stripAdsFromText(t);
                                return new Response(cleaned, {
                                    status: resp.status,
                                    statusText: resp.statusText,
                                    headers: resp.headers
                                });
                            }).catch(function() { return resp; });
                        }
                        return resp;
                    });
                };
            } catch (e) {}

            // Hook XHR
            try {
                var _open = XMLHttpRequest.prototype.open;
                var _send = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__aryUrl = url || '';
                    return _open.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    var xhr = this;
                    var url = (xhr.__aryUrl || '').toLowerCase();
                    if (url.indexOf('/youtubei/') !== -1 || url.indexOf('player') !== -1) {
                        xhr.addEventListener('readystatechange', function() {
                            if (xhr.readyState === 4 && xhr.responseText) {
                                try {
                                    var cleaned = stripAdsFromText(xhr.responseText);
                                    Object.defineProperty(xhr, 'responseText', { get: function() { return cleaned; } });
                                    try {
                                        Object.defineProperty(xhr, 'response', { get: function() { return cleaned; } });
                                    } catch (e) {}
                                } catch (e) {}
                            }
                        });
                    }
                    return _send.apply(this, arguments);
                };
            } catch (e) {}

            /* ===== 2. CSS skin + hide ads + sticky player ===== */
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
                ytm-thumbnail-cover, .video-thumbnail-img {
                    border-radius: 14px !important;
                }
                #player, #player-container-id, .html5-video-player {
                    background-color: #000000 !important;
                }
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
                #ary-sticky-spacer { display: none; width: 100%; height: 0; }
                #ary-sticky-spacer.ary-active { display: block; height: 28vh; }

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
                ytm-action-companion-ad-renderer,
                ytm-paid-content-overlay-renderer,
                .ytp-ad-module,
                .ytp-ad-overlay-container,
                .ytp-ad-player-overlay,
                .ytp-ad-player-overlay-layout,
                .ytp-ad-image-overlay,
                .ytp-ad-text-overlay,
                .ytp-ad-progress,
                .ytp-ad-progress-list,
                .ad-showing .ytp-ad-text,
                .ytp-paid-content-overlay,
                [ad-slot-id],
                [is-ad] {
                    display: none !important;
                    height: 0 !important;
                    max-height: 0 !important;
                    opacity: 0 !important;
                    pointer-events: none !important;
                    visibility: hidden !important;
                }
            `;
            (document.head || document.documentElement).appendChild(style);

            /* ===== 3. Sticky mini player ===== */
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
                if (!onWatch) { setMini(false); return; }
                const rect = container.getBoundingClientRect();
                const shouldMini = window.scrollY > Math.max(80, rect.height * 0.45) || rect.bottom < rect.height * 0.55;
                setMini(shouldMini);
            }
            window.addEventListener('scroll', onScrollOrTouch, { passive: true });
            window.addEventListener('touchmove', onScrollOrTouch, { passive: true });
            setInterval(onScrollOrTouch, 400);

            /* ===== 4. Aggressive ad killer (safe for main video) ===== */
            let handlingAd = false;
            let lastSkipAt = 0;
            let savedRate = 1.0;
            let savedMuted = false;

            function isAdPlaying(player, video) {
                if (!player) return false;
                if (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')) return true;
                if (document.querySelector('.ytp-ad-player-overlay, .ytp-ad-module, .ytp-ad-text, .ytp-ad-preview-container')) return true;
                // short duration + ad UI remnants often means pre-roll
                if (video && isFinite(video.duration) && video.duration > 0 && video.duration <= 45) {
                    if (document.querySelector('[class*="ad-"], [id*="ad-"]')) return true;
                }
                return false;
            }

            function cleanAdsAndSkip() {
                wipeInitial();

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
                    'ytm-action-companion-ad-renderer',
                    'ytm-paid-content-overlay-renderer'
                ];
                adSelectors.forEach(function(sel) {
                    document.querySelectorAll(sel).forEach(function(el) {
                        el.remove();
                        if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                    });
                });

                var now = Date.now();
                if (now - lastSkipAt >= 250) {
                    var skipButtons = document.querySelectorAll(
                        '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, .ytp-ad-skip-button-container button, button[aria-label*="Skip"], button[aria-label*="Lewati"], button[class*="skip-ad"], .ytp-ad-skip-button-text'
                    );
                    if (skipButtons.length > 0) {
                        lastSkipAt = now;
                        skipButtons.forEach(function(btn) {
                            try {
                                btn.click();
                                if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                            } catch (e) {}
                        });
                    }
                }

                var player = document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                if (player && video) {
                    var ad = isAdPlaying(player, video);
                    if (ad) {
                        if (!handlingAd) {
                            handlingAd = true;
                            savedRate = video.playbackRate || 1.0;
                            savedMuted = video.muted;
                            if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                        }
                        try {
                            video.muted = true;
                            video.playbackRate = 16;
                            // Jump near end for short ad clips only
                            if (isFinite(video.duration) && video.duration > 0 && video.duration <= 90) {
                                if (video.currentTime < video.duration - 0.25) {
                                    video.currentTime = Math.max(0, video.duration - 0.1);
                                }
                            }
                        } catch (e) {}
                    } else if (handlingAd) {
                        handlingAd = false;
                        try {
                            video.muted = savedMuted;
                            video.playbackRate = savedRate || 1.0;
                        } catch (e) {}
                    }
                }
            }

            try {
                Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
            } catch (e) {}

            var observer = new MutationObserver(function() { cleanAdsAndSkip(); });
            observer.observe(document.documentElement, { childList: true, subtree: true, attributes: false });
            setInterval(cleanAdsAndSkip, 300);

            var lastHref = location.href;
            setInterval(function() {
                if (location.href !== lastHref) {
                    lastHref = location.href;
                    miniActive = false;
                    handlingAd = false;
                    setTimeout(function() {
                        wipeInitial();
                        cleanAdsAndSkip();
                        onScrollOrTouch();
                    }, 200);
                }
            }, 600);
        })();
    """.trimIndent()
}
