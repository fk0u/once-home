package tech.kousozo.tahoetv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.kousozo.tahoetv.core.I18n
import tech.kousozo.tahoetv.core.TvLink

/** Pictures picked on this phone: read the right way up, never larger than needed. */
internal object Photos {
    /** The picture behind [uri], upright, its longer side under 2 × [max]. Blocking; IOException when it can't be read. */
    fun load(c: Context, uri: Uri, max: Int): Bitmap {
        fun open() = c.contentResolver.openInputStream(uri) ?: throw IOException("no picture")
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2
        val b = try { open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } } catch (e: OutOfMemoryError) { null }
            ?: throw IOException("can't read that picture")
        val turn = runCatching { open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)
        val m = Matrix().apply {
            when (turn) {
                2 -> setScale(-1f, 1f); 3 -> setRotate(180f); 4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }; 6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }; 8 -> setRotate(-90f)
            }
        }
        return if (m.isIdentity) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }
}

/** Where a picture sits in its frame: [zoom] 1 just fills it, [x]/[y] move the middle, in frame widths. */
private data class Crop(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun rect(b: Bitmap, fw: Float, fh: Float): RectF {
        val s = maxOf(fw / b.width, fh / b.height) * zoom
        val w = b.width * s; val h = b.height * s
        val l = (fw - w) / 2 + x * fw; val t = (fh - h) / 2 + y * fw
        return RectF(l, t, l + w, t + h)
    }

    /** The same, moved back so the frame stays covered. */
    fun inside(b: Bitmap, aspect: Float): Crop {
        val fh = 1f / aspect; val s = maxOf(1f / b.width, fh / b.height) * zoom
        val mx = ((b.width * s - 1f) / 2).coerceAtLeast(0f); val my = ((b.height * s - fh) / 2).coerceAtLeast(0f)
        return copy(x = x.coerceIn(-mx, mx), y = y.coerceIn(-my, my))
    }
}

/** "Photo to TV": pick a picture, place it, and it becomes the TV's profile photo or wallpaper. No account needed. */
@Composable
fun PhotoToTvPage() {
    val c = LocalContext.current
    val lang = PhoneRegion.language
    val scope = rememberCoroutineScope()
    fun t(k: String) = I18n.get(lang, "photo.$k")
    val dev = remember(Pairing.tick) { Sync.devices(c).active() }
    var avatar by remember { mutableStateOf(true) }
    var pic by remember { mutableStateOf<Bitmap?>(null) }
    var crop by remember { mutableStateOf(Crop()) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    val aspect = if (avatar) 1f else 16f / 9f
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) scope.launch {
            busy = true; note = ""
            val r = withContext(Dispatchers.IO) { runCatching { Photos.load(c, u, 1920) } }
            busy = false; bad = r.isFailure
            r.onSuccess { pic = it; crop = Crop() }.onFailure { note = t("err_open") }
        }
    }
    fun choose(a: Boolean) { avatar = a; note = ""; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    PageScaffold(t("to_tv"), if (dev == null) t("no_tv") else dev.name.ifBlank { "ONCE" }) {
        val b = pic
        if (dev != null && b == null) {
            MenuGroup(null) {
                MenuRow(Icons.Rounded.AccountCircle, t("avatar"), t("avatar_sub")) { if (!busy) choose(true) }
                MenuRow(Icons.Rounded.Wallpaper, t("wall"), t("wall_sub")) { if (!busy) choose(false) }
            }
        } else if (dev != null && b != null) {
            Text(t("crop_hint"), color = Tahoe.Dim, fontSize = TypeScale.Body)
            val img = remember(b) { b.asImageBitmap() }
            val shape = if (avatar) CircleShape else RoundedCornerShape(20.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                KeepLtr {
                    Canvas(
                        Modifier.widthIn(max = if (avatar) 340.dp else 720.dp).fillMaxWidth().aspectRatio(aspect).clip(shape).background(Color.Black)
                            .border(1.dp, Tahoe.Stroke, shape)
                            .semantics { contentDescription = t(if (avatar) "avatar" else "wall") }
                            .pointerInput(b, avatar) {
                                detectTransformGestures { _, pan, z, _ ->
                                    if (!busy) crop = crop.copy(zoom = (crop.zoom * z).coerceIn(1f, 4f), x = crop.x + pan.x / size.width, y = crop.y + pan.y / size.width).inside(b, aspect)
                                }
                            },
                    ) {
                        val r = crop.rect(b, size.width, size.height)
                        drawImage(img, dstOffset = IntOffset(r.left.toInt(), r.top.toInt()), dstSize = IntSize(r.width().toInt() + 1, r.height().toInt() + 1))
                    }
                }
            }
            Slider(crop.zoom, { crop = crop.copy(zoom = it).inside(b, aspect) }, valueRange = 1f..4f, enabled = !busy,
                modifier = Modifier.semantics { contentDescription = t("zoom") },
                colors = SliderDefaults.colors(thumbColor = Tahoe.Accent, activeTrackColor = Tahoe.Accent))
            PrimaryButton(t(if (busy) "sending" else "send"), enabled = !busy) {
                busy = true; note = ""
                val at = crop; val asAvatar = avatar
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        runCatching {
                            val w = if (asAvatar) 512 else 1920; val h = if (asAvatar) 512 else 1080
                            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            out.eraseColor(tech.kousozo.tahoetv.core.Brand.NIGHT) // behind a see-through picture
                            android.graphics.Canvas(out).drawBitmap(b, null, at.rect(b, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                            val jpeg = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
                            out.recycle()
                            TvLink.uploadPicture(dev.host, dev.token, if (asAvatar) "avatar" else "wallpaper", jpeg, lang)
                        }
                    }
                    busy = false; bad = r.isFailure
                    r.onSuccess { shown -> pic = null; note = t(if (shown) "done" else "classic") }.onFailure { note = it.message ?: t("err_failed") }
                }
            }
            SecondaryButton(t("pick")) { if (!busy) choose(avatar) }
        }
        if (note.isNotEmpty()) Text(note, color = if (bad) Tahoe.Bad else Tahoe.Good, fontSize = TypeScale.Body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}
