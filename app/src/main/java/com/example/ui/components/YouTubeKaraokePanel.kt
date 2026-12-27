package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.*

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeKaraokePanel(
    isCapturingAudio: Boolean,
    onStartAudioCapture: () -> Unit,
    isTestTrackPlaying: Boolean = false,
    onToggleTestTrack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("Karaoke pop hits with lyrics") }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isMutedWebView by remember { mutableStateOf(false) }

    val quickGenres = listOf(
        "Pop Hits" to "Karaoke pop hits with lyrics",
        "Acoustic" to "Acoustic karaoke backing track",
        "Rock Ballad" to "Rock ballad karaoke instrumental",
        "Dangdut" to "Dangdut karaoke tanpa vokal lirik",
        "R&B / Soul" to "R&B soul karaoke instrumental",
        "80s & 90s" to "80s 90s karaoke classics with lyrics"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("youtube_karaoke_panel"),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(StudioCardBorder))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isExpanded = !isExpanded }
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = "Karaoke Icon",
                        tint = MusicCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "YOUTUBE KARAOKE PLAYER",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = StudioTextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = if (isCapturingAudio) MusicCyan.copy(alpha = 0.2f) else StudioSurfaceVariant,
                        shape = RoundedCornerShape(4.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isCapturingAudio) MusicCyan else StudioTextMuted
                        )
                    ) {
                        Text(
                            text = if (isCapturingAudio) "● ROUTED TO MUSIC BUS" else "○ DIRECT AUDIO",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCapturingAudio) MusicCyan else StudioTextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onToggleTestTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isTestTrackPlaying) VuGreen else StudioSurfaceVariant
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("test_backing_track_btn")
                    ) {
                        Icon(
                            imageVector = if (isTestTrackPlaying) Icons.Default.MusicNote else Icons.Default.MusicOff,
                            contentDescription = null,
                            tint = if (isTestTrackPlaying) StudioBackground else StudioTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isTestTrackPlaying) "TEST GROOVE ON" else "TEST GROOVE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isTestTrackPlaying) StudioBackground else StudioTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))

                    if (!isCapturingAudio) {
                        Button(
                            onClick = onStartAudioCapture,
                            colors = ButtonDefaults.buttonColors(containerColor = MusicCyanDark),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("enable_route_capture_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cable,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ROUTE AUDIO", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Expand toggle",
                            tint = StudioTextSecondary
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    // Search bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search karaoke song, artist or title...", fontSize = 12.sp, color = StudioTextMuted) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("youtube_search_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MusicCyan,
                                unfocusedBorderColor = StudioCardBorder,
                                focusedTextColor = StudioTextPrimary,
                                unfocusedTextColor = StudioTextPrimary,
                                focusedContainerColor = StudioSurfaceVariant,
                                unfocusedContainerColor = StudioSurfaceVariant
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = StudioTextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val html = generateKaraokeEmbedHtml(searchQuery)
                                webViewInstance?.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MusicCyan),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("youtube_search_btn")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = StudioBackground, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SEARCH", color = StudioBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    // Quick Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickGenres.forEach { (label, query) ->
                            FilterChip(
                                selected = searchQuery == query,
                                onClick = {
                                    searchQuery = query
                                    val html = generateKaraokeEmbedHtml(query)
                                    webViewInstance?.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MusicCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = MusicCyan,
                                    containerColor = StudioSurfaceVariant,
                                    labelColor = StudioTextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = searchQuery == query,
                                    borderColor = if (searchQuery == query) MusicCyan else StudioCardBorder
                                )
                            )
                        }
                    }

                    // WebView Container
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioCardBorder, RoundedCornerShape(8.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"

                                    webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            super.onPageStarted(view, url, favicon)
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            super.onReceivedError(view, request, error)
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            // Keep all navigation inside this WebView frame
                                            return false
                                        }
                                    }
                                    webChromeClient = WebChromeClient()

                                    val initialHtml = generateKaraokeEmbedHtml(searchQuery)
                                    loadDataWithBaseURL("https://www.youtube.com", initialHtml, "text/html", "UTF-8", null)
                                    webViewInstance = this
                                }
                            },
                            update = { webView ->
                                webViewInstance = webView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Player Transport Controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    webViewInstance?.evaluateJavascript("play();", null)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MusicCyan),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MusicCyan),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PLAY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    webViewInstance?.evaluateJavascript("pause();", null)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StudioCardBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PAUSE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    webViewInstance?.evaluateJavascript("restart();", null)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextSecondary),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StudioCardBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("RESTART", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Mute toggle (to ensure no duplicate audio when routing internal audio capture)
                        TextButton(
                            onClick = {
                                isMutedWebView = !isMutedWebView
                                webViewInstance?.evaluateJavascript("setMuted($isMutedWebView);", null)
                            }
                        ) {
                            Icon(
                                imageVector = if (isMutedWebView) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = if (isMutedWebView) MasterRed else StudioTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isMutedWebView) "Raw Muted (Routed)" else "Raw Audio On",
                                fontSize = 11.sp,
                                color = if (isMutedWebView) MasterRed else StudioTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun generateKaraokeEmbedHtml(searchQuery: String): String {
    val escaped = searchQuery.replace("'", "\\'").replace("\"", "\\\"")
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>
            * { box-sizing: border-box; }
            html, body {
              margin: 0; padding: 0; width: 100%; height: 100%;
              background-color: #0E0F12; color: #F2F4F7;
              font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
              overflow: hidden;
            }
            #container {
              width: 100%; height: 100%; position: relative;
              display: flex; flex-direction: column; justify-content: center; align-items: center;
            }
            #player {
              width: 100%; height: 100%; border: none;
            }
            .loading-hud {
              position: absolute; top: 0; left: 0; width: 100%; height: 100%;
              display: flex; flex-direction: column; justify-content: center; align-items: center;
              background-color: #0E0F12; z-index: 10; pointer-events: none;
            }
            .pulse-ring {
              width: 36px; height: 36px; border-radius: 50%;
              border: 3px solid #00E5FF; border-top-color: transparent;
              animation: spin 1s linear infinite; margin-bottom: 8px;
            }
            @keyframes spin { 0% { transform: rotate(0deg); } 100% { transform: rotate(360deg); } }
            .track-title { font-size: 12px; font-weight: bold; color: #00E5FF; text-align: center; padding: 0 16px; }
            .subtitle { font-size: 10px; color: #9096A2; margin-top: 3px; }
          </style>
        </head>
        <body>
          <div id="container">
            <div id="loading" class="loading-hud">
              <div class="pulse-ring"></div>
              <div class="track-title">rsDAWroid Karaoke Engine</div>
              <div class="subtitle">$escaped</div>
            </div>
            <div id="player"></div>
          </div>

          <script>
            var player;
            function hideLoader() {
              var l = document.getElementById('loading');
              if (l) l.style.display = 'none';
            }

            var tag = document.createElement('script');
            tag.src = "https://www.youtube.com/iframe_api";
            var firstScriptTag = document.getElementsByTagName('script')[0];
            firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                height: '100%',
                width: '100%',
                playerVars: {
                  'autoplay': 1,
                  'controls': 1,
                  'playsinline': 1,
                  'rel': 0,
                  'modestbranding': 1,
                  'listType': 'search',
                  'list': '$escaped',
                  'origin': 'https://www.youtube.com'
                },
                events: {
                  'onReady': function(e) { hideLoader(); e.target.playVideo(); },
                  'onStateChange': function(e) { if (e.data == 1) hideLoader(); },
                  'onError': function(e) { hideLoader(); }
                }
              });
            }

            function play() { if (player && player.playVideo) player.playVideo(); }
            function pause() { if (player && player.pauseVideo) player.pauseVideo(); }
            function restart() { if (player && player.seekTo) { player.seekTo(0); player.playVideo(); } }
            function setMuted(m) {
              if (player) {
                if (m) player.mute(); else player.unMute();
              }
            }

            setTimeout(hideLoader, 3000);
          </script>
        </body>
        </html>
    """.trimIndent()
}
