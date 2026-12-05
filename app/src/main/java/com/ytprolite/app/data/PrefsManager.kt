package com.ytprolite.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class AdBlockConfig(
    val method1Network: Boolean = true,
    val method2Css: Boolean = true,
    val method3AutoSkip: Boolean = true,
    val method4JsonPatch: Boolean = true,
    val method5PopupKiller: Boolean = true,
    val backgroundPlay: Boolean = true,
    val autoPip: Boolean = true,
    val humanizedComment: Boolean = true,
    val verifyPublicTick: Boolean = true
)

data class TrackedChannel(
    val name: String,
    val channelId: String
)

data class TrackedComment(
    val id: String,
    val videoId: String,
    val channelName: String,
    val channelShortName: String,
    val profileName: String,
    val fullText: String,
    val shortText: String,
    val isPublic: Boolean,
    val checkCount: Int,
    val createdAt: Long,
    val publishedAt: Long = 0L
)

data class VirtualDeviceProfile(
    val label: String,
    val userAgent: String,
    val platform: String,
    val vendor: String,
    val hardwareConcurrency: Int,
    val deviceMemory: Int
)

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("ytpro_premium_prefs", Context.MODE_PRIVATE)

    val virtualDevices: List<VirtualDeviceProfile> = listOf(
        VirtualDeviceProfile(
            label = "Pixel 8 Pro",
            userAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.88 Mobile Safari/537.36",
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            hardwareConcurrency = 8,
            deviceMemory = 8
        ),
        VirtualDeviceProfile(
            label = "Galaxy S24 Ultra",
            userAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.6533.103 Mobile Safari/537.36",
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            hardwareConcurrency = 8,
            deviceMemory = 12
        ),
        VirtualDeviceProfile(
            label = "OnePlus 12",
            userAgent = "Mozilla/5.0 (Linux; Android 14; CPH2581) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.186 Mobile Safari/537.36",
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            hardwareConcurrency = 8,
            deviceMemory = 12
        ),
        VirtualDeviceProfile(
            label = "Xiaomi 14",
            userAgent = "Mozilla/5.0 (Linux; Android 14; 23127PN0CG) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.127 Mobile Safari/537.36",
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            hardwareConcurrency = 8,
            deviceMemory = 8
        ),
        VirtualDeviceProfile(
            label = "Nothing Phone 2",
            userAgent = "Mozilla/5.0 (Linux; Android 14; A065) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.6533.64 Mobile Safari/537.36",
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            hardwareConcurrency = 8,
            deviceMemory = 8
        )
    )

    fun getDeviceForProfile(index: Int): VirtualDeviceProfile {
        return virtualDevices[index.coerceIn(0, virtualDevices.lastIndex)]
    }

    fun getAdBlockConfig(): AdBlockConfig = AdBlockConfig(
        method1Network = prefs.getBoolean("m1_network", true),
        method2Css = prefs.getBoolean("m2_css", true),
        method3AutoSkip = prefs.getBoolean("m3_autoskip", true),
        method4JsonPatch = prefs.getBoolean("m4_json", true),
        method5PopupKiller = prefs.getBoolean("m5_popup", true),
        backgroundPlay = prefs.getBoolean("bg_play", true),
        autoPip = prefs.getBoolean("auto_pip", true),
        humanizedComment = prefs.getBoolean("humanized_comment", true),
        verifyPublicTick = prefs.getBoolean("verify_public_tick", true)
    )

    fun saveAdBlockConfig(cfg: AdBlockConfig) {
        prefs.edit()
            .putBoolean("m1_network", cfg.method1Network)
            .putBoolean("m2_css", cfg.method2Css)
            .putBoolean("m3_autoskip", cfg.method3AutoSkip)
            .putBoolean("m4_json", cfg.method4JsonPatch)
            .putBoolean("m5_popup", cfg.method5PopupKiller)
            .putBoolean("bg_play", cfg.backgroundPlay)
            .putBoolean("auto_pip", cfg.autoPip)
            .putBoolean("humanized_comment", cfg.humanizedComment)
            .putBoolean("verify_public_tick", cfg.verifyPublicTick)
            .apply()
    }

    var activeProfileIndex: Int
        get() = prefs.getInt("active_profile", 0).coerceIn(0, 4)
        set(value) = prefs.edit().putInt("active_profile", value.coerceIn(0, 4)).apply()

    fun getProfileName(index: Int): String {
        return prefs.getString("profile_name_$index", "P${index + 1}") ?: "P${index + 1}"
    }

    fun setProfileName(index: Int, name: String) {
        prefs.edit().putString("profile_name_$index", name.trim().ifEmpty { "P${index + 1}" }).apply()
    }

    fun getProfileProxy(index: Int): String {
        return prefs.getString("profile_proxy_$index", "")?.trim().orEmpty()
    }

    fun setProfileProxy(index: Int, proxyUrl: String) {
        prefs.edit().putString("profile_proxy_$index", proxyUrl.trim()).apply()
    }

    var monitorEnabled: Boolean
        get() = prefs.getBoolean("monitor_enabled", true)
        set(value) = prefs.edit().putBoolean("monitor_enabled", value).apply()

    var beepSoundEnabled: Boolean
        get() = prefs.getBoolean("beep_sound", true)
        set(value) = prefs.edit().putBoolean("beep_sound", value).apply()

    var voiceAnnounceEnabled: Boolean
        get() = prefs.getBoolean("voice_announce", false)
        set(value) = prefs.edit().putBoolean("voice_announce", value).apply()

    fun getLastCommentTime(profileIndex: Int): Long = prefs.getLong("last_cmt_ts_$profileIndex", 0L)
    fun setLastCommentTime(profileIndex: Int, ts: Long) {
        prefs.edit().putLong("last_cmt_ts_$profileIndex", ts).apply()
    }

    fun getLastGlobalCommentTime(): Long = prefs.getLong("last_global_cmt_ts", 0L)
    fun setLastGlobalCommentTime(ts: Long) {
        prefs.edit().putLong("last_global_cmt_ts", ts).apply()
    }

    // --- Persistent Tracked Comments Store (stores ALL comments with Channel Short Name & Comment Short Text) ---
    @Synchronized
    fun getTrackedComments(): List<TrackedComment> {
        val raw = prefs.getString("tracked_comments_v23_json", "[]") ?: "[]"
        val result = mutableListOf<TrackedComment>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val chFull = o.optString("channelName", "YouTube").ifBlank { "YouTube" }
                val chShort = o.optString("channelShortName", makeShort(chFull, 15))
                result.add(
                    TrackedComment(
                        id = o.optString("id"),
                        videoId = o.optString("videoId"),
                        channelName = chFull,
                        channelShortName = chShort,
                        profileName = o.optString("profileName", "P1"),
                        fullText = o.optString("fullText"),
                        shortText = o.optString("shortText"),
                        isPublic = o.optBoolean("isPublic", false),
                        checkCount = o.optInt("checkCount", 0),
                        createdAt = o.optLong("createdAt", 0L),
                        publishedAt = o.optLong("publishedAt", 0L)
                    )
                )
            }
        }
        return result.sortedByDescending { it.createdAt }
    }

    @Synchronized
    private fun saveTrackedComments(list: List<TrackedComment>) {
        val trimmed = list.sortedByDescending { it.createdAt }.take(30)
        val arr = JSONArray()
        for (c in trimmed) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("videoId", c.videoId)
                put("channelName", c.channelName)
                put("channelShortName", c.channelShortName)
                put("profileName", c.profileName)
                put("fullText", c.fullText)
                put("shortText", c.shortText)
                put("isPublic", c.isPublic)
                put("checkCount", c.checkCount)
                put("createdAt", c.createdAt)
                put("publishedAt", c.publishedAt)
            })
        }
        prefs.edit().putString("tracked_comments_v23_json", arr.toString()).apply()
    }

    @Synchronized
    fun addTrackedComment(
        videoId: String,
        channelName: String,
        profileName: String,
        commentText: String
    ): TrackedComment {
        val cleanText = commentText.trim().replace(Regex("\\s+"), " ")
        val cleanChannel = channelName.trim().replace(Regex("\\s+"), " ").ifBlank { "Channel" }
        val existing = getTrackedComments().toMutableList()
        val now = System.currentTimeMillis()

        // Deduplicate if captured by both Smart Reply and fetch hook within 15 seconds
        val dup = existing.find {
            it.videoId == videoId &&
                it.profileName == profileName &&
                it.fullText.equals(cleanText, ignoreCase = true) &&
                (now - it.createdAt) < 15_000L
        }
        if (dup != null) {
            if (dup.channelName == "Channel" && cleanChannel != "Channel") {
                updateTrackedCommentChannel(dup.id, cleanChannel)
            }
            return dup
        }

        val item = TrackedComment(
            id = "cmt_${now}_${existing.size}",
            videoId = videoId,
            channelName = cleanChannel,
            channelShortName = makeShort(cleanChannel, 15),
            profileName = profileName,
            fullText = cleanText,
            shortText = makeShort(cleanText, 24),
            isPublic = false,
            checkCount = 0,
            createdAt = now
        )
        existing.add(0, item)
        saveTrackedComments(existing)
        return item
    }

    @Synchronized
    fun updateTrackedComment(
        id: String,
        isPublic: Boolean,
        resolvedChannelName: String? = null,
        incrementCheck: Boolean = true
    ): TrackedComment? {
        val list = getTrackedComments().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val old = list[idx]
        val finalCh = if (!resolvedChannelName.isNullOrBlank() && (old.channelName == "Channel" || old.channelName == "YouTube")) {
            resolvedChannelName.trim()
        } else {
            old.channelName
        }
        val updated = old.copy(
            channelName = finalCh,
            channelShortName = makeShort(finalCh, 15),
            isPublic = isPublic,
            checkCount = if (incrementCheck) old.checkCount + 1 else old.checkCount,
            publishedAt = if (isPublic && old.publishedAt == 0L) System.currentTimeMillis() else old.publishedAt
        )
        list[idx] = updated
        saveTrackedComments(list)
        return updated
    }

    @Synchronized
    fun updateTrackedCommentChannel(id: String, channelName: String) {
        val list = getTrackedComments().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val cleanCh = channelName.trim().ifBlank { return }
        list[idx] = list[idx].copy(
            channelName = cleanCh,
            channelShortName = makeShort(cleanCh, 15)
        )
        saveTrackedComments(list)
    }

    @Synchronized
    fun clearTrackedComments() {
        prefs.edit().putString("tracked_comments_v23_json", "[]").apply()
    }

    private fun makeShort(raw: String, maxLen: Int): String {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        return if (clean.length > maxLen) clean.take(maxLen).trimEnd() + ".." else clean
    }

    // --- Tracked Channels ---
    fun getTrackedChannels(): List<TrackedChannel> {
        val raw = prefs.getStringSet("tracked_channels", emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size == 2 && parts[1].isNotBlank()) {
                TrackedChannel(parts[0].trim(), parts[1].trim())
            } else null
        }.sortedBy { it.name }
    }

    fun addTrackedChannel(name: String, channelId: String) {
        val current = (prefs.getStringSet("tracked_channels", emptySet()) ?: emptySet()).toMutableSet()
        current.add("${name.trim()}|${channelId.trim()}")
        prefs.edit().putStringSet("tracked_channels", current).apply()
    }

    fun getLastVideoId(channelId: String): String? = prefs.getString("last_vid_$channelId", null)
    fun setLastVideoId(channelId: String, videoId: String) {
        prefs.edit().putString("last_vid_$channelId", videoId).apply()
    }

    fun wasChannelLive(channelId: String): Boolean = prefs.getBoolean("was_live_$channelId", false)
    fun setChannelLive(channelId: String, live: Boolean) {
        prefs.edit().putBoolean("was_live_$channelId", live).apply()
    }
}
