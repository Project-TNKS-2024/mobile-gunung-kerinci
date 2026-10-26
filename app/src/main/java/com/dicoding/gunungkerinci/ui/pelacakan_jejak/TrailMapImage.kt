package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.ImageLoader
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Size
import com.dicoding.gunungkerinci.R

/** Bundled copies of the supplied route maps, also available while offline. */
internal fun trailMapFallback(url: String): Int? {
    val path = runCatching { java.net.URI(url).path }.getOrNull() ?: return null
    if (!path.startsWith("/images/trail-maps/kersik-tuo/")) return null
    val filename = path.substringAfterLast('/')
    val phaseMap = when (filename) {
        "kersik-tuo-naik.webp" -> R.drawable.trail_map_kersik_tuo_naik
        "kersik-tuo-turun.webp" -> R.drawable.trail_map_kersik_tuo_turun
        "pintu-rimba-naik.webp" -> R.drawable.trail_map_pintu_rimba_naik
        "pintu-rimba-turun.webp" -> R.drawable.trail_map_pintu_rimba_turun
        "bangku-panjang-naik.webp" -> R.drawable.trail_map_bangku_panjang_naik
        "bangku-panjang-turun.webp" -> R.drawable.trail_map_bangku_panjang_turun
        "batu-lumut-naik.webp" -> R.drawable.trail_map_batu_lumut_naik
        "batu-lumut-turun.webp" -> R.drawable.trail_map_batu_lumut_turun
        "pondok-panorama-naik.webp" -> R.drawable.trail_map_pondok_panorama_naik
        "pondok-panorama-turun.webp" -> R.drawable.trail_map_pondok_panorama_turun
        "shelter-1-naik.webp" -> R.drawable.trail_map_shelter_1_naik
        "shelter-1-turun.webp" -> R.drawable.trail_map_shelter_1_turun
        "shelter-2-naik.webp" -> R.drawable.trail_map_shelter_2_naik
        "shelter-2-turun.webp" -> R.drawable.trail_map_shelter_2_turun
        "shelter-3-naik.webp" -> R.drawable.trail_map_shelter_3_naik
        "shelter-3-turun.webp" -> R.drawable.trail_map_shelter_3_turun
        "batu-gantung-naik.webp" -> R.drawable.trail_map_batu_gantung_naik
        "batu-gantung-turun.webp" -> R.drawable.trail_map_batu_gantung_turun
        "tugu-yudha-naik.webp" -> R.drawable.trail_map_tugu_yudha_naik
        "tugu-yudha-turun.webp" -> R.drawable.trail_map_tugu_yudha_turun
        "puncak-kerinci-naik.webp" -> R.drawable.trail_map_puncak_kerinci_naik
        else -> null
    }
    if (phaseMap != null) return phaseMap
    val legacyName = if (filename.endsWith(".webp")) filename.removeSuffix(".webp") + ".png" else filename
    return when (legacyName) {
        "kersik-tuo.png" -> R.drawable.trail_map_kersik_tuo
        "pintu-rimba.png" -> R.drawable.trail_map_pintu_rimba
        "pos-1-bangku-panjang.png" -> R.drawable.trail_map_pos_1_bangku_panjang
        "pos-2-batu-lumut.png" -> R.drawable.trail_map_pos_2_batu_lumut
        "pos-3-pondok-panorama.png" -> R.drawable.trail_map_pos_3_pondok_panorama
        "shelter-1.png" -> R.drawable.trail_map_shelter_1
        "shelter-2.png" -> R.drawable.trail_map_shelter_2
        "shelter-3.png" -> R.drawable.trail_map_shelter_3
        "tugu-yudha.png" -> R.drawable.trail_map_tugu_yudha
        "puncak-kerinci.png" -> R.drawable.trail_map_puncak_kerinci
        else -> null
    }
}

@Composable
internal fun TrailMapImage(url: String?, position: String) {
    if (url.isNullOrBlank()) {
        Text("Peta untuk lokasi ini belum tersedia.", color = JejakTextSecondary)
        return
    }
    var expanded by remember(url) { mutableStateOf(false) }
    var mapAspectRatio by remember(url) { mutableFloatStateOf(1f) }
    Column {
        MapContent(
            url, position,
            Modifier.fillMaxWidth().aspectRatio(mapAspectRatio)
                .clickable(onClickLabel = "Perbesar peta") { expanded = true },
            onAspectRatio = { mapAspectRatio = it }
        )
        TextButton(onClick = { expanded = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Ketuk untuk memperbesar peta")
        }
    }
    if (expanded) {
        Dialog(
            onDismissRequest = { expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
                var scale by remember(url) { mutableFloatStateOf(1f) }
                var offset by remember(url) { mutableStateOf(Offset.Zero) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(position, color = Color.White, modifier = Modifier.weight(1f).padding(start = 16.dp))
                    TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                        Text("Atur ulang", color = Color.White)
                    }
                    TextButton(onClick = { expanded = false }) {
                        Text("Tutup", color = Color.White)
                    }
                }
                BoxWithConstraints(
                    Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val viewportWidth = with(density) { maxWidth.toPx() }
                    val viewportHeight = with(density) { maxHeight.toPx() }
                    val imageWidth = minOf(viewportWidth, viewportHeight * mapAspectRatio)
                    val imageHeight = imageWidth / mapAspectRatio
                    MapContent(
                        url, position,
                        Modifier.fillMaxSize().pointerInput(url, viewportWidth, viewportHeight) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                val focus = centroid - Offset(viewportWidth / 2, viewportHeight / 2)
                                val proposed = (offset - focus) * (newScale / scale) + focus + pan
                                val maxX = ((imageWidth * newScale - viewportWidth) / 2).coerceAtLeast(0f)
                                val maxY = ((imageHeight * newScale - viewportHeight) / 2).coerceAtLeast(0f)
                                offset = Offset(proposed.x.coerceIn(-maxX, maxX), proposed.y.coerceIn(-maxY, maxY))
                                scale = newScale
                            }
                        }.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                    )
                }
                Text(
                    "Cubit untuk zoom · Geser untuk melihat detail",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun MapContent(url: String, position: String, modifier: Modifier, onAspectRatio: (Float) -> Unit = {}) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    val fallback = remember(url) { trailMapFallback(url) }
    val context = LocalContext.current
    val defaultImageLoader = context.imageLoader
    val imageLoader = remember(url, defaultImageLoader) {
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        if (host in setOf("127.0.0.1", "localhost", "[::1]", "::1")) {
            // ADB reverse works even when Android reports no active Wi-Fi/mobile network.
            ImageLoader.Builder(context).networkObserverEnabled(false).build()
        } else defaultImageLoader
    }
    DisposableEffect(imageLoader) {
        onDispose {
            if (imageLoader !== defaultImageLoader) imageLoader.shutdown()
        }
    }
    val request = remember(url, attempt, context) {
        ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).build()
    }
    key(attempt) {
        SubcomposeAsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = "Peta posisi saat ini: $position",
            contentScale = ContentScale.Fit,
            modifier = modifier,
            onSuccess = { state ->
                val drawable = state.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    onAspectRatio(drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight)
                }
            },
            loading = {
                if (fallback != null) BundledMapImage(fallback, position, onAspectRatio)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = JejakBlue)
                }
            },
            error = {
                if (fallback != null) BundledMapImage(fallback, position, onAspectRatio)
                else Column(
                    Modifier.fillMaxSize().background(JejakWhite),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Peta belum berhasil dimuat.", color = JejakTextSecondary)
                    TextButton(onClick = { attempt++ }) { Text("Coba lagi") }
                }
            }
        )
    }
}

@Composable
private fun BundledMapImage(resourceId: Int, position: String, onAspectRatio: (Float) -> Unit) {
    val painter = painterResource(resourceId)
    val size = painter.intrinsicSize
    LaunchedEffect(resourceId, size) {
        if (size.width > 0 && size.height > 0) onAspectRatio(size.width / size.height)
    }
    Image(
        painter,
        contentDescription = "Peta tersimpan: $position",
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Fit
    )
}
