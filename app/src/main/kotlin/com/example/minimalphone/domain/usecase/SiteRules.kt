package com.example.minimalphone.domain.usecase

/** Knows which websites are just another way into an app, so both can be blocked together. */
object SiteRules {
    private val domainsByPackage: Map<String, List<String>> = mapOf(
        "com.instagram.android" to listOf("instagram.com"),
        "com.instagram.lite" to listOf("instagram.com"),
        "com.instagram.barcelona" to listOf("threads.com", "threads.net"),
        "com.facebook.katana" to listOf("facebook.com", "fb.com", "fb.watch"),
        "com.facebook.lite" to listOf("facebook.com", "fb.com", "fb.watch"),
        "com.google.android.youtube" to listOf("youtube.com", "youtu.be"),
        "com.google.android.apps.youtube.music" to listOf("music.youtube.com"),
        "com.twitter.android" to listOf("x.com", "twitter.com"),
        "com.zhiliaoapp.musically" to listOf("tiktok.com"),
        "com.ss.android.ugc.trill" to listOf("tiktok.com"),
        "com.snapchat.android" to listOf("snapchat.com"),
        "com.reddit.frontpage" to listOf("reddit.com"),
        "com.pinterest" to listOf("pinterest.com"),
        "com.linkedin.android" to listOf("linkedin.com"),
        "com.whatsapp" to listOf("web.whatsapp.com"),
        "org.telegram.messenger" to listOf("web.telegram.org"),
        "com.discord" to listOf("discord.com"),
        "com.quora.android" to listOf("quora.com"),
        "com.tumblr" to listOf("tumblr.com"),
        "com.netflix.mediaclient" to listOf("netflix.com"),
        "tv.twitch.android.app" to listOf("twitch.tv"),
        "com.amazon.mShop.android.shopping" to listOf("amazon.com"),
        "in.amazon.mShop.android.shopping" to listOf("amazon.in"),
        "com.flipkart.android" to listOf("flipkart.com"),
    )

    /** Whether blocking [packageName] also blocks a website. */
    fun hasWebsite(packageName: String): Boolean = packageName in domainsByPackage

    /** The apps whose website [host] is. The closest match wins, so YouTube Music is not YouTube. */
    fun packagesFor(host: String): Set<String> {
        val matches = domainsByPackage.flatMap { (app, domains) ->
            domains.filter { host == it || host.endsWith(".$it") }.map { app to it }
        }
        val closest = matches.maxOfOrNull { (_, domain) -> domain.length } ?: return emptySet()
        return matches.filter { (_, domain) -> domain.length == closest }.map { (app, _) -> app }.toSet()
    }

    /** The host in an address bar's text, or null if it holds something else, such as a search. */
    fun hostOf(address: String): String? {
        val host = address.trim().trim('\u200E')
            .substringAfter("://")
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfter('@').substringBefore(':')
            .lowercase()
            // "reddit.com." is a valid way to write reddit.com.
            .removeSuffix(".")
        return host.takeIf { '.' in it && it.none(Char::isWhitespace) }
    }
}
