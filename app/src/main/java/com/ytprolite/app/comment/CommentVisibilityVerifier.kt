package com.ytprolite.app.comment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object CommentVisibilityVerifier {

    data class VerificationResult(
        val isPublic: Boolean,
        val resolvedChannelName: String? = null
    )

    /**
     * Publicly checks (logged-out, without user cookies) whether a posted comment
     * is visible in the video's public "Newest first" or "Top" comment feed.
     * Also resolves the video's real channel name if missing.
     */
    suspend fun checkCommentPublicVisibility(
        videoId: String,
        commentText: String
    ): VerificationResult = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || commentText.isBlank()) {
            return@withContext VerificationResult(false, null)
        }
        val targetNormalized = normalizeText(commentText)
        if (targetNormalized.isEmpty()) return@withContext VerificationResult(false, null)
        val targetKey = targetNormalized.take(32)

        val clients = listOf(
            Pair("WEB", "2.20250115.01.00"),
            Pair("MWEB", "2.20250115.01.00")
        )

        var resolvedChannel: String? = null
        for ((clientName, clientVersion) in clients) {
            val res = runCatching {
                checkWithClient(videoId, targetKey, clientName, clientVersion)
            }.getOrNull()
            if (res != null) {
                if (resolvedChannel.isNullOrBlank() && !res.resolvedChannelName.isNullOrBlank()) {
                    resolvedChannel = res.resolvedChannelName
                }
                if (res.isPublic) {
                    return@withContext VerificationResult(true, resolvedChannel)
                }
            }
        }
        VerificationResult(false, resolvedChannel)
    }

    private fun checkWithClient(
        videoId: String,
        targetKey: String,
        clientName: String,
        clientVersion: String
    ): VerificationResult {
        val ctxObj = JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", clientName)
                put("clientVersion", clientVersion)
                put("hl", "en")
                put("gl", "IN")
            })
        }

        val nextPayload = JSONObject().apply {
            put("videoId", videoId)
            put("context", ctxObj)
        }

        val nextStr = postJson(
            "https://www.youtube.com/youtubei/v1/next?prettyPrint=false",
            nextPayload.toString()
        ) ?: return VerificationResult(false, null)

        val nextJson = JSONObject(nextStr)
        val channelName = extractChannelOwnerName(nextJson)

        if (containsCommentInJson(nextJson, targetKey)) {
            return VerificationResult(true, channelName)
        }

        // Step 1: Locate comments section continuation token(s)
        val commentTokens = LinkedHashSet<String>()
        collectCommentSectionTokens(nextJson, commentTokens)

        // Step 2: Fetch comments section & extract "Newest first" sort token
        val newestTokens = LinkedHashSet<String>()
        for (token in commentTokens.take(3)) {
            val respStr = postContinuation(token, ctxObj) ?: continue
            val respJson = JSONObject(respStr)
            if (containsCommentInJson(respJson, targetKey)) {
                return VerificationResult(true, channelName)
            }
            collectNewestSortTokens(respJson, newestTokens)
        }

        // Step 3: Fetch "Newest first" public comments page (where fresh comments appear first)
        for (newestTok in newestTokens.take(2)) {
            val newestStr = postContinuation(newestTok, ctxObj) ?: continue
            val newestJson = JSONObject(newestStr)
            if (containsCommentInJson(newestJson, targetKey)) {
                return VerificationResult(true, channelName)
            }
        }

        return VerificationResult(false, channelName)
    }

    private fun postContinuation(token: String, ctxObj: JSONObject): String? {
        val payload = JSONObject().apply {
            put("continuation", token)
            put("context", ctxObj)
        }
        return postJson("https://www.youtube.com/youtubei/v1/next?prettyPrint=false", payload.toString())
    }

    private fun normalizeText(raw: String): String {
        return raw.lowercase().replace(Regex("\\s+"), " ").trim()
    }

    private fun extractChannelOwnerName(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val owner = node.optJSONObject("videoOwnerRenderer")
                if (owner != null) {
                    val t = owner.optJSONObject("title")?.let { extractTextObject(it) }
                    if (!t.isNullOrBlank()) return t.trim()
                }
                val slimOwner = node.optJSONObject("slimOwnerRenderer")
                if (slimOwner != null) {
                    val t = slimOwner.optJSONObject("title")?.let { extractTextObject(it) }
                    if (!t.isNullOrBlank()) return t.trim()
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = extractChannelOwnerName(node.opt(keys.next()))
                    if (!found.isNullOrBlank()) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = extractChannelOwnerName(node.opt(i))
                    if (!found.isNullOrBlank()) return found
                }
            }
        }
        return null
    }

    private fun containsCommentInJson(node: Any?, targetKey: String): Boolean {
        when (node) {
            is JSONObject -> {
                val payload = node.optJSONObject("commentEntityPayload")
                if (payload != null) {
                    val text = payload.optJSONObject("properties")
                        ?.optJSONObject("content")
                        ?.optString("content")
                        .orEmpty()
                    if (text.isNotBlank() && normalizeText(text).contains(targetKey)) return true
                }

                val contentText = node.optJSONObject("contentText")
                if (contentText != null) {
                    val extracted = extractTextObject(contentText)
                    if (extracted.isNotBlank() && normalizeText(extracted).contains(targetKey)) return true
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    if (containsCommentInJson(node.opt(keys.next()), targetKey)) return true
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (containsCommentInJson(node.opt(i), targetKey)) return true
                }
            }
        }
        return false
    }

    private fun extractTextObject(obj: JSONObject): String {
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val content = obj.optString("content")
        if (content.isNotBlank()) return content
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    private fun collectCommentSectionTokens(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val targetId = node.optString("targetId")
                val sectionId = node.optString("sectionIdentifier")
                if (targetId.contains("comment", ignoreCase = true) ||
                    sectionId.contains("comment", ignoreCase = true)
                ) {
                    extractTokensUnder(node, out)
                }
                if (node.has("commentsEntryPointHeaderRenderer") || node.has("commentThreadRenderer")) {
                    extractTokensUnder(node, out)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectCommentSectionTokens(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectCommentSectionTokens(node.opt(i), out)
                }
            }
        }
    }

    private fun collectNewestSortTokens(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val sortMenu = node.optJSONObject("sortFilterSubMenuRenderer")
                if (sortMenu != null) {
                    val items = sortMenu.optJSONArray("subMenuItems")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val title = item.optString("title").lowercase()
                            val token = item.optJSONObject("serviceEndpoint")
                                ?.optJSONObject("continuationCommand")
                                ?.optString("token")
                                .orEmpty()
                            if (token.isNotBlank() && (title.contains("newest") || i == 1)) {
                                out.add(token)
                            }
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectNewestSortTokens(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectNewestSortTokens(node.opt(i), out)
                }
            }
        }
    }

    private fun extractTokensUnder(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val cc = node.optJSONObject("continuationCommand")
                if (cc != null) {
                    val t = cc.optString("token")
                    if (t.length > 20) out.add(t)
                }
                val nextCont = node.optJSONObject("nextContinuationData")
                if (nextCont != null) {
                    val t = nextCont.optString("continuation")
                    if (t.length > 20) out.add(t)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    extractTokensUnder(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractTokensUnder(node.opt(i), out)
                }
            }
        }
    }

    private fun postJson(urlStr: String, body: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }
}
