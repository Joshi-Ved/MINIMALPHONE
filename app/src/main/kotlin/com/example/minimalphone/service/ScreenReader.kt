package com.example.minimalphone.service

import android.view.accessibility.AccessibilityNodeInfo

/** The only code that reads what is on screen. It keeps nothing and sends nothing anywhere. */
object ScreenReader {
    private const val MAX_NODES = 400

    /** Address bar view of each supported browser. */
    private val addressBars = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.chrome.beta" to "com.chrome.beta:id/url_bar",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
        "com.brave.browser" to "com.brave.browser:id/url_bar",
        "com.vivaldi.browser" to "com.vivaldi.browser:id/url_bar",
        "com.opera.browser" to "com.opera.browser:id/url_field",
        "com.duckduckgo.mobile.android" to "com.duckduckgo.mobile.android:id/omnibarTextInput",
    )

    /** Whether the address bar of [packageName] can be read. Other browsers get round website blocks. */
    fun isBrowser(packageName: String): Boolean = packageName in addressBars

    /** The address being shown, or null if it is hidden or still being typed. */
    fun address(browser: String, root: AccessibilityNodeInfo?): String? {
        val viewId = addressBars[browser] ?: return null
        if (root?.packageName?.toString() != browser) return null
        return root.findAccessibilityNodeInfosByViewId(viewId)
            .firstOrNull { !it.isFocused }
            ?.text?.toString()
    }

    /** All visible text under [root], from the top level down, looking at no more than [MAX_NODES] views. */
    fun texts(root: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        val queue = ArrayDeque(listOf(root))
        var visited = 0
        while (queue.isNotEmpty() && visited++ < MAX_NODES) {
            val node = queue.removeFirst()
            node.text?.toString()?.takeIf(String::isNotBlank)?.let(texts::add)
            for (index in 0 until node.childCount) node.getChild(index)?.let(queue::addLast)
        }
        return texts
    }
}
