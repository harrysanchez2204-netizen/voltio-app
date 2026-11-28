package edu.utp.evchargemanager.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Carga una foto guardada en el almacenamiento interno sin bloquear la interfaz:
 * reduce su tamaño ([maxSizePx]) para no gastar memoria y la gira según los datos EXIF
 * (las cámaras guardan muchas fotos "acostadas").
 */
object PhotoLoader {
    suspend fun load(path: String, maxSizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            if (!file.exists() || file.length() == 0L) return@runCatching null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSizePx || bounds.outHeight / (sample * 2) >= maxSizePx) {
                sample *= 2
            }
            val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching null

            val rotation = when (ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val result: Bitmap = if (rotation == 0f) bitmap else Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation) }, true
            )
            result.asImageBitmap()
        }.getOrNull()
    }
}

private sealed interface PhotoState {
    data object Loading : PhotoState
    data class Loaded(val image: ImageBitmap) : PhotoState
    data object Missing : PhotoState
}

/** Muestra una foto de reporte; si el archivo no existe, muestra un aviso en lugar de fallar. */
@Composable
fun PhotoImage(
    path: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    maxSizePx: Int = 1024,
    contentScale: ContentScale = ContentScale.Crop
) {
    val state by produceState<PhotoState>(PhotoState.Loading, path, maxSizePx) {
        value = PhotoLoader.load(path, maxSizePx)?.let { PhotoState.Loaded(it) } ?: PhotoState.Missing
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when (val current = state) {
            PhotoState.Loading -> CircularProgressIndicator()
            PhotoState.Missing -> Text(
                text = "Foto no disponible",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(8.dp)
            )
            is PhotoState.Loaded -> Image(
                bitmap = current.image,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
