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
                NewsSource("ABP माझा", "मराठी • Free YouTube Live", "https://www.youtube.com/@ABPMajha/live"),
                NewsSource("TV9 Marathi", "मराठी • Free YouTube Live", "https://www.youtube.com/@TV9MarathiLive/live"),
                NewsSource("ABP News", "हिंदी • Free YouTube Live", "https://www.youtube.com/@ABPNews/live"),
                NewsSource("TV9 Bharatvarsh", "हिंदी • Free official live", "https://www.tv9hindi.com/youtube")
            )
            val ePapers = listOf(
                NewsSource("eSakal", "मराठी • सकाळ ई-पेपर", "https://epaper.esakal.com/smartepaper/UI/"),
                NewsSource("eLokmat", "मराठी • लोकमत ई-पेपर", "https://epaper.lokmat.com/"),
                NewsSource("eDeshonnati", "मराठी • देशोन्नती ई-पेपर", "https://epaper.deshonnati.com/")
            )
            val documents = listOf(
                NewsSource("भारत सरकार — Documents", "अधिकृत अहवाल / PDF", "https://www.india.gov.in/my-government/documents"),
                NewsSource("PIB — Press Releases", "सरकारी बातम्या", "https://www.pib.gov.in/indexd.aspx"),
                NewsSource("India Code", "कायदे व अधिनियम", "https://www.indiacode.nic.in/"),
                NewsSource("Digital Sansad Library", "संसदीय अहवाल / PDF", "https://sansad.in/ls/knowledge-centre/introduction"),
                NewsSource("e-Gazette of India", "राजपत्र / अधिसूचना", "https://egazette.gov.in/")
            )
            val activeSources = when (section) {
                "LIVE NEWS" -> sources
                "E-PAPERS" -> ePapers
                else -> documents
            }
            LaunchedEffect(section, selected) {
                browser?.loadUrl(activeSources.getOrNull(selected)?.url ?: activeSources.first().url)
            }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF050B16), surface = Color(0xFF0B1A2B),
                primary = cyan, onBackground = Color(0xFFEAF6FF), onSurface = Color(0xFFEAF6FF)
            )) {
                Column(Modifier.fillMaxSize().background(Color(0xFF050B16)).padding(12.dp)) {
                    Text("J.A.R.V.I.S. // INTELLIGENCE HUB", color = cyan, fontSize = 16.sp)
                    Text("LIVE NEWS • MARATHI E-PAPERS • OFFICIAL DOCUMENTS", color = Color(0xFF9AB4C9), fontSize = 9.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("LIVE NEWS", "E-PAPERS", "DOCUMENTS").forEach { item ->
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
                        OutlinedButton(onClick = { browser?.reload() }) { Text("RELOAD", fontSize = 9.sp) }
                        OutlinedButton(onClick = {
                            activeSources.getOrNull(selected)?.let {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url)))
                            }
                        }) { Text("OPEN OFFICIAL SOURCE", fontSize = 9.sp) }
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
                    Text("टीप: बातम्या व ई-पेपर संबंधित प्रकाशकांच्या अधिकृत संकेतस्थळांवर उघडतात. काही आवृत्त्या, संग्रह किंवा पृष्ठांसाठी नोंदणी / सदस्यता लागू शकते. जाहिराती आणि इंटरनेट डेटा लागू शकतो.",
                        color = Color(0xFF9AB4C9), fontSize = 9.sp, lineHeight = 13.sp)
                }
            }
        }
    }

}
