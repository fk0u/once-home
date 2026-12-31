package tech.kousozo.tahoetv.core

/**
 * The broadcaster's own web player as one more source of a channel: the page it puts on its site for everyone, played
 * whole, its adverts included. For national channels whose other addresses often refuse: Trans TV and Trans7 come from a
 * licence server that turns many TVs away (403) and from an address that now wants a pass only that page gets.
 * Only pages their owner lets others show are listed (CNN and CNBC Indonesia don't). webos/app/js/lib.js keeps the same list.
 */
object OfficialPlayer {
    private val PAGES = mapOf(
        "transtv" to "https://20.detik.com/watch/livestreaming-transtv?smartautoplay=true",
        "trans7" to "https://20.detik.com/watch/livestreaming-trans7?smartautoplay=true",
        "rcti" to "https://m.rctiplus.com/tv/rcti",
        "mnctv" to "https://m.rctiplus.com/tv/mnctv",
        "gtv" to "https://m.rctiplus.com/tv/gtv",
        "inews" to "https://m.rctiplus.com/tv/inews",
    )

    @JvmStatic fun page(channelName: String): String? =
        PAGES[LocalTv.cleanName(channelName).lowercase().filter { it.isLetterOrDigit() }]

    @JvmStatic fun isPage(url: String?): Boolean = url != null && url in PAGES.values

    /**
     * [ranked] (best first) with the channel's official player in it: after the sources that need no licence, before the
     * ones [refused] a licence here, the ones known dead and the ones whose best picture is under 360 lines. A licensed source nobody refused yet is tried first, once.
     * RCTI+ stations: "dead" is not enough to go before them. Their direct streams do play here, one slow answer or a
     * network cut marks them dead for 15 minutes, and their page stops guests after a while.
     */
    @JvmStatic fun place(channelName: String, ranked: List<M3u.Channel>, refused: Set<String>): List<M3u.Channel> {
        val page = page(channelName) ?: return ranked
        fun dead(c: M3u.Channel) = SourceHealth.status(c.url)?.live == false
        fun blurry(c: M3u.Channel) = LocalTv.isDeprioritizedSource(c.url) || SourceHealth.isBlurry(c.url)
        val lastResort = "rctiplus.com" in page
        val (out, usable) = ranked.filterNot { it.url == page }
            .partition { it.url in refused || SourceHealth.isBanned(it.url) || blurry(it) || (!lastResort && dead(it)) }
        val own = M3u.Channel(channelName, page, ranked.firstOrNull()?.logo, null, drm = true) // drm: it can't be recorded
        return if (dead(own)) usable + out + own else usable + own + out
    }

    /** Lays the player over the whole page (RCTI+ is a page for phones). */
    const val FIT_JS = "(function(){if(document.getElementById('once-fit'))return;var s=document.createElement('style');s.id='once-fit';" +
        "s.textContent='.rplus-jw-container,#jwplayer-rctiplus{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-width:none!important}';" +
        "(document.head||document.documentElement).appendChild(s)})()"

    /** Detik's player (Trans TV, Trans7) goes down when the line stutters, but back up to its best quality (720p, 0.74
     *  Mbit/s; there is no 1080p) only on a line that measures 1.06 Mbit/s, so a TV on 0.9 stayed at 480p for good.
     *  Set on the running player, whenever it appears: up as soon as the line carries it. Its automatic quality still goes down on a slower one.
     *  Run as early as possible; more than once is fine. */
    const val BEST_JS = "(function(){if(window.__onceBest||!/(^|\\.)detik\\.com$/.test(location.hostname))return;window.__onceBest=1;var n=0,t=setInterval(function(){" +
        "try{var d=window.detikVideo,h=d&&d.vars&&d.vars.hlsjsInstance;if(d&&d.hlsjsconf)d.hlsjsconf.abrBandWidthUpFactor=0.95;" +
        "if(h&&h.config){h.config.abrBandWidthUpFactor=0.95;clearInterval(t)}}catch(e){}if(++n>600)clearInterval(t)},100)})()"

    /** Seconds the picture has run, "" while there is none. Turns the sound on: pages start silent when they fear the
     *  browser would block them, and the viewer chose this channel. */
    const val WATCH_JS = "(function(){var a=document.getElementsByTagName('video'),b=null,i;for(i=0;i<a.length;i++)if(!a[i].paused&&a[i].videoWidth>0&&a[i].readyState>1)b=a[i];" +
        "if(!b)return '';if(b.muted){try{if(window.jwplayer){jwplayer().setMute(false);jwplayer().setVolume(100)}}catch(e){}b.muted=false;b.volume=1}return b.currentTime.toFixed(1)})()"

    const val PAUSE_JS = "(function(){var a=document.getElementsByTagName('video'),i;for(i=0;i<a.length;i++)if(!a[i].paused){a[i].setAttribute('data-once','1');a[i].pause()}})()"
    const val PLAY_JS = "(function(){var a=document.getElementsByTagName('video'),i;for(i=0;i<a.length;i++)if(a[i].getAttribute('data-once')){a[i].removeAttribute('data-once');a[i].play()}})()"
}
