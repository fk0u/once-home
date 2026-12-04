package tech.kousozo.tahoetv.core

import org.json.JSONObject

/**
 * Admin-set version rules from once.kousozo.tech (`GET /api/public/version-policy`): per platform
 * (`tv`, `phone`, `desktop`, `webos`) a minimum version and a list of blocked versions. An app that falls
 * under them must update before it can be used.
 */
object VersionPolicy {
    const val URL = "https://once.kousozo.tech/api/public/version-policy"

    data class Rule(val min: String, val blocked: List<String>, val message: String)

    @JvmStatic
    fun parse(json: String, platform: String): Rule? = runCatching {
        val o = JSONObject(json).optJSONObject(platform) ?: return null
        val b = o.optJSONArray("blocked")
        Rule(o.optString("min"), (0 until (b?.length() ?: 0)).map { b!!.optString(it) }.filter { it.isNotBlank() }, o.optString("message"))
    }.getOrNull()

    /** True when [version] is below the rule's minimum (empty = none) or listed as blocked. */
    @JvmStatic
    fun blocks(rule: Rule?, version: String): Boolean {
        if (rule == null || version.isBlank()) return false
        if (rule.blocked.any { Updates.compare(it, version) == 0 }) return true
        return rule.min.isNotBlank() && Updates.compare(version, rule.min) < 0
    }

    /** Fetches the rule for [platform]; null when offline (an unreachable server never locks anyone out). */
    @JvmStatic
    fun fetch(platform: String): Rule? = runCatching { parse(Web.get(URL, 8_000), platform) }.getOrNull()
}
