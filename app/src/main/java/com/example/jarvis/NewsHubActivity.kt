package com.example.jarvis

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private data class NewsSource(val title: String, val language: String, val url: String)

class NewsHubActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 11, 22)
        window.navigationBarColor = android.graphics.Color.rgb(5, 11, 22)
        setContent {
            var section by remember { mutableStateOf("LIVE NEWS") }
            var selected by remember { mutableStateOf(0) }
            var browser by remember { mutableStateOf<WebView?>(null) }
            val cyan = Color(0xFF45D7FF)
            val sources = listOf(
                NewsSource("ABP माझा", "मराठी", "https://marathi.abplive.com/live-tv"),
                NewsSource("ABP News", "हिंदी", "https://www.abplive.com/live-tv"),
                NewsSource("Zee 24 Taas", "मराठी", "https://www.zee5.com/live-tv/zee-24-taas/0-9-zee24taas"),
                NewsSource("ZEE5 News Channels", "मराठी + हिंदी", "https://www.zee5.com/live-tv/genre/news-channels"),
                NewsSource("TV9 News", "मराठी + हिंदी", "https://www.tv9.com/")
            )
            val documents = listOf(
                NewsSource("भारत सरकार — Documents", "अधिकृत अहवाल / PDF", "https://www.india.gov.in/my-government/documents"),
                NewsSource("PIB — Press Releases", "सरकारी बातम्या", "https://www.pib.gov.in/indexd.aspx"),
                NewsSource("India Code", "कायदे व अधिनियम", "https://www.indiacode.nic.in/"),
                NewsSource("Digital Sansad Library", "संसदीय अहवाल / PDF", "https://sansad.in/ls/knowledge-centre/introduction"),
                NewsSource("e-Gazette of India", "राजपत्र / अधिसूचना", "https://egazette.gov.in/")
            )
            val activeSources = if (section == "LIVE NEWS") sources else documents
            LaunchedEffect(section, selected) {
                browser?.loadUrl(activeSources.getOrNull(selected)?.url ?: activeSources.first().url)
            }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF050B16), surface = Color(0xFF0B1A2B),
                primary = cyan, onBackground = Color(0xFFEAF6FF), onSurface = Color(0xFFEAF6FF)
            )) {
                Column(Modifier.fillMaxSize().background(Color(0xFF050B16)).padding(12.dp)) {
                    Text("J.A.R.V.I.S. // INTELLIGENCE HUB", color = cyan, fontSize = 16.sp)
                    Text("LIVE STREAMS • VERIFIED DOCUMENT PORTALS", color = Color(0xFF9AB4C9), fontSize = 9.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("LIVE NEWS", "DOCUMENTS").forEach { item ->
                            FilterChip(selected = section == item, onClick = {
                                section = item
                                selected = 0
                            }, label = { Text(item, fontSize = 11.sp) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeSources.forEachIndexed { index, source ->
                            FilterChip(selected = selected == index, onClick = { selected = index },
                                label = { Text(source.title, fontSize = 10.sp) })
                        }
                    }
                    Text(activeSources.getOrNull(selected)?.language ?: "", color = cyan, fontSize = 10.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            browser?.evaluateJavascript(
                                "document.querySelectorAll('video').forEach(v => v.paused ? v.play() : v.pause());", null
                            )
                        }) { Text("PLAY / PAUSE", fontSize = 9.sp) }
                        OutlinedButton(onClick = { browser?.reload() }) { Text("RELOAD", fontSize = 9.sp) }
                        OutlinedButton(onClick = {
                            activeSources.getOrNull(selected)?.let {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url)))
                            }
                        }) { Text("OPEN EXTERNAL", fontSize = 9.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.safeBrowsingEnabled = true
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                browser = this
                                loadUrl(activeSources.first().url)
                            }
                        },
                        update = { browser = it }
                    )
                    Text("टीप: Live playback आणि उपलब्धता संबंधित broadcaster/platform व इंटरनेटवर अवलंबून आहे. काही streams साठी login किंवा subscription लागू शकते.",
                        color = Color(0xFF9AB4C9), fontSize = 9.sp, lineHeight = 13.sp)
                }
            }
        }
    }

    override fun onBackPressed() {
        setContent {
            // Back navigation is handled by the Android system when the user exits this hub.
        }
        super.onBackPressed()
    }
}
