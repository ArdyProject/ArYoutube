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
        "ads.youtube.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/get_midroll_",
        "/ad_data_204",
        "/pcs/activeview",
        "/generate_204?ad"
    )

    fun isAdRequest(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val full = uri.toString().lowercase()

        if (host.endsWith("googlevideo.com") || host.endsWith("ytimg.com") || host.endsWith("ggpht.com")) {
            return false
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

                #player, #player-container-id, .html5-video-player, video.html5-main-video {
                    background-color: #000000 !important;
                    opacity: 1 !important;
                    visibility: visible !important;
                }

                ytm-ad-slot-renderer,
                ytd-ad-slot-renderer,
                ytm-promoted-sparkles-web-renderer,
                ytm-promoted-video-renderer,
                ytm-companion-ad-renderer,
                ytm-statement-banner-renderer,
                ytm-mealbar-promo-renderer,
                ytm-banner-promo-renderer,
                .ytp-ad-module,
                .ytp-ad-overlay-container,
                .ytp-ad-player-overlay,
                .ad-showing .ytp-ad-text,
                [ad-slot-id],
                [is-ad] {
                    display: none !important;
                    height: 0 !important;
                    max-height: 0 !important;
                    opacity: 0 !important;
                    pointer-events: none !important;
                }
            `;
            (document.head || document.documentElement).appendChild(style);

            let savedRate = 1.0;
            let savedMuted = false;
            let handlingAd = false;

            function cleanAdsAndSkip() {
                const adSelectors = [
                    'ytm-ad-slot-renderer',
                    'ytm-promoted-sparkles-web-renderer',
                    'ytm-promoted-video-renderer',
                    'ytm-companion-ad-renderer',
                    'ytm-mealbar-promo-renderer',
                    '.ytp-ad-overlay-container'
                ];
                adSelectors.forEach(sel => {
                    document.querySelectorAll(sel).forEach(el => {
                        el.remove();
                        if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                    });
                });

                const skipButtons = document.querySelectorAll(
                    '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, button[aria-label*="Skip"], button[aria-label*="Lewati"]'
                );
                skipButtons.forEach(btn => {
                    try {
                        btn.click();
                        if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                    } catch (e) {}
                });

                const player = document.querySelector('.html5-video-player');
                const video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                if (player && video) {
                    const isAd = player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting');
                    if (isAd) {
                        if (!handlingAd) {
                            handlingAd = true;
                            savedRate = video.playbackRate || 1.0;
                            savedMuted = video.muted;
                            if (window.AryoutubeBridge) window.AryoutubeBridge.onAdBlocked();
                        }
                        video.muted = true;
                        video.playbackRate = 16.0;
                        if (isFinite(video.duration) && video.duration > 0) {
                            video.currentTime = video.duration;
                        }
                    } else if (handlingAd) {
                        handlingAd = false;
                        video.muted = savedMuted;
                        video.playbackRate = savedRate;
                    }
                }
            }

            Object.defineProperty(document, 'hidden', { get: () => false });
            Object.defineProperty(document, 'visibilityState', { get: () => 'visible' });
            document.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);

            const observer = new MutationObserver(() => cleanAdsAndSkip());
            observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true });
            setInterval(cleanAdsAndSkip, 350);
        })();
    """.trimIndent()
}
