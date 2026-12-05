package com.ytprolite.app.web

import android.webkit.JavascriptInterface

interface YTBridgeListener {
    fun onAdBlocked(method: String)
    fun onChannelLive(channelName: String, profileName: String)
    fun onChannelBlueDot(channelName: String, profileName: String)
    fun onCommentReply(channelName: String, profileName: String, preview: String)
    fun onQuickReplyStatus(success: Boolean, message: String)
    fun onCommentPostedForVerification(
        videoId: String,
        channelName: String,
        commentText: String,
        profileName: String
    )
    fun onVideoPlaybackState(isPlaying: Boolean, title: String)
}

class YTJsBridge(private val listener: YTBridgeListener) {

    @JavascriptInterface
    fun onAdBlocked(method: String) = listener.onAdBlocked(method)

    @JavascriptInterface
    fun onChannelLive(channelName: String, profileName: String) =
        listener.onChannelLive(channelName, profileName)

    @JavascriptInterface
    fun onChannelBlueDot(channelName: String, profileName: String) =
        listener.onChannelBlueDot(channelName, profileName)

    @JavascriptInterface
    fun onCommentReply(channelName: String, profileName: String, preview: String) =
        listener.onCommentReply(channelName, profileName, preview)

    @JavascriptInterface
    fun onQuickReplyStatus(success: Boolean, message: String) =
        listener.onQuickReplyStatus(success, message)

    @JavascriptInterface
    fun onCommentPostedForVerification(
        videoId: String,
        channelName: String,
        commentText: String,
        profileName: String
    ) = listener.onCommentPostedForVerification(videoId, channelName, commentText, profileName)

    @JavascriptInterface
    fun onVideoPlaybackState(isPlaying: Boolean, title: String) =
        listener.onVideoPlaybackState(isPlaying, title)
}
