package com.clipsnap.app

/** Turns yt-dlp / ffmpeg / Android errors into one plain sentence for the user. */
object Errors {

    // Order matters: the first match wins, so specific phrases come before broad ones.
    private val rules: List<Pair<Regex, String>> = listOf(
        "requested format is not available" to "That quality isn't available for this video. Try Best or a lower quality.",
        "permission denied|eacces" to
            "ClipSnap isn't allowed to save files. Open ClipSnap, allow storage access, then try again.",
        "no space left|enospc" to "Your phone's storage is full. Free some space and try again.",
        "private video" to "This video is private.",
        "members-only|join this channel" to "This video is for channel members only.",
        "confirm your age|age-restricted|inappropriate for some users" to
            "This video is age-restricted, so it can't be downloaded without signing in.",
        "not a bot" to "YouTube is temporarily blocking downloads from this connection. Try again later, or switch between Wi-Fi and mobile data.",
        "premieres in|this live event will begin|is not currently live" to "This video hasn't started yet.",
        "is live|live stream|livestream" to "Live streams can be clipped once they have finished.",
        "unavailable|not available|has been removed|does not exist|http error 404" to
            "This video is unavailable. It may have been removed or blocked in your country.",
        "unsupported url" to "This link isn't a video ClipSnap can open. Use a YouTube or Facebook video link.",
        "registered users|log ?in|cookies" to "This video needs a login. Only public videos can be downloaded.",
        "unable to download webpage|failed to resolve|unknownhost|timed out|network is unreachable|" +
            "connection (reset|refused|aborted)|temporary failure in name resolution|ssl" to
            "Couldn't reach the video site. Check your internet connection and try again.",
        "http error 403|forbidden|unable to extract|nsig|signature" to
            "The video site refused the download, usually because it changed something. ClipSnap updates its download engine for this; try again in a few minutes.",
    ).map { (pattern, msg) -> Regex(pattern, RegexOption.IGNORE_CASE) to msg }

    fun friendly(e: Throwable): String {
        val text = e.message.orEmpty()
        rules.firstOrNull { it.first.containsMatchIn(text) }?.let { return it.second }
        return "Something went wrong: " + (lastLine(text).take(140).ifBlank { e.javaClass.simpleName })
    }

    /** Errors that usually mean yt-dlp is out of date with the site: worth updating and retrying once. */
    fun looksOutdated(e: Throwable): Boolean =
        Regex("http error 403|unable to extract|nsig|signature|forbidden", RegexOption.IGNORE_CASE)
            .containsMatchIn(e.message.orEmpty())

    private fun lastLine(s: String) =
        s.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().removePrefix("ERROR:").trim()
}
