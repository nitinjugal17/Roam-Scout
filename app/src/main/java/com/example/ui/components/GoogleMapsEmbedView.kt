package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

/**
 * Interactive keyless Google Maps embed powered by Android WebView.
 * Renders real Google Maps streets, POIs, labels, transit, and satellite controls
 * without requiring a Maps SDK billing key.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleMapsEmbedView(
    centerLat: Double,
    centerLon: Double,
    queryLabel: String?,
    zoom: Int = 14,
    langCode: String = "en",
    modifier: Modifier = Modifier
) {
    var isLoading by remember { mutableStateOf(true) }

    val embedUrl = remember(centerLat, centerLon, queryLabel, zoom, langCode) {
        val safeLang = langCode.ifBlank { "en" }
        val qParam = if (!queryLabel.isNullOrBlank()) {
            Uri.encode("$queryLabel @ $centerLat,$centerLon")
        } else {
            String.format(Locale.US, "%.5f,%.5f", centerLat, centerLon)
        }
        "https://maps.google.com/maps?q=$qParam&z=${zoom.coerceIn(10, 18)}&hl=$safeLang&output=embed"
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        setSupportZoom(true)
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url ?: return false
                            val host = target.host.orEmpty()
                            return if (host.contains("google.com") && target.path?.startsWith("/maps") == true) {
                                false
                            } else {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, target))
                                }
                                true
                            }
                        }
                    }
                    tag = embedUrl
                    loadUrl(embedUrl)
                }
            },
            update = { webView ->
                if (webView.tag != embedUrl) {
                    isLoading = true
                    webView.tag = embedUrl
                    webView.loadUrl(embedUrl)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("google_maps_embed_webview")
        )

        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
