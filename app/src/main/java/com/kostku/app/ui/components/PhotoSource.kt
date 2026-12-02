package com.kostku.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.SubcomposeAsyncImage
import com.kostku.app.ui.theme.Green50
import com.kostku.app.ui.theme.Green700
import com.kostku.app.ui.theme.Ink600
import com.kostku.app.ui.theme.Ink900
import com.kostku.app.ui.theme.Line
import com.kostku.app.ui.theme.White
import com.kostku.app.util.ImageStorage
import com.kostku.app.util.photoModel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Membuka kamera bawaan HP. [front] = true meminta kamera depan (selfie). Permintaan kamera depan
 * memakai beberapa "extra" tidak resmi yang dikenali kebanyakan aplikasi kamera; jika tidak dikenali,
 * kamera tetap terbuka dan pengguna bisa membalik kamera sendiri.
 */
private class TakePictureContract(private val front: Boolean) : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent =
        Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, input)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply {
                if (front) {
                    putExtra("android.intent.extras.CAMERA_FACING", 1)
                    putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                    putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                }
            }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == Activity.RESULT_OK
}

/** Status pemilih foto: [importing] = foto sedang disiapkan (diperkecil & diputar sesuai EXIF). */
@Stable
class PhotoPicker internal constructor(
    private val openCameraFn: () -> Unit,
    private val openGalleryFn: () -> Unit
) {
    var importing by mutableStateOf(false)
        internal set

    fun openCamera() = openCameraFn()
    fun openGallery() = openGalleryFn()
}

/**
 * Pemilih foto dari kamera ATAU album. Foto hasil pilihan disalin ke penyimpanan aplikasi lalu
 * path-nya dikirim ke [onPicked].
 */
@Composable
fun rememberPhotoPicker(
    prefix: String,
    frontCamera: Boolean = false,
    onError: (String) -> Unit,
    onPicked: (String) -> Unit
): PhotoPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnError by rememberUpdatedState(onError)
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val holder = remember { arrayOfNulls<PhotoPicker>(1) }

    fun import(uri: Uri) {
        val picker = holder[0] ?: return
        picker.importing = true
        scope.launch {
            val path = ImageStorage.importImage(context, uri, prefix)
            picker.importing = false
            if (path == null) currentOnError("Foto tidak dapat dibaca. Coba foto lain.") else currentOnPicked(path)
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) import(uri)
    }
    val camera = rememberLauncherForActivityResult(TakePictureContract(frontCamera)) { ok ->
        val uri = cameraUri?.let(Uri::parse)
        if (ok && uri != null) import(uri)
    }

    return remember {
        PhotoPicker(
            openCameraFn = {
                runCatching {
                    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                    val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    cameraUri = uri.toString()
                    camera.launch(uri)
                }.onFailure { currentOnError("Kamera tidak dapat dibuka di HP ini.") }
            },
            openGalleryFn = {
                runCatching {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.onFailure { currentOnError("Album foto tidak dapat dibuka.") }
            }
        ).also { holder[0] = it }
    }
}

/** Lembar pilihan sumber foto: "Ambil foto" (kamera) atau "Pilih dari album". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSourceSheet(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    cameraLabel: String = "Ambil foto",
    cameraHint: String = "Buka kamera HP sekarang"
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ink900)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink600)
            Spacer(Modifier.height(18.dp))
            SourceOption(Icons.Outlined.PhotoCamera, cameraLabel, cameraHint) { onDismiss(); onCamera() }
            Spacer(Modifier.height(10.dp))
            SourceOption(Icons.Outlined.PhotoLibrary, "Pilih dari album", "Gunakan foto yang sudah ada di galeri") { onDismiss(); onGallery() }
        }
    }
}

@Composable
private fun SourceOption(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = White,
        border = BorderStroke(1.dp, Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Green50, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Green700)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Ink900)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = Ink600)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Ink600)
        }
    }
}

/**
 * Foto profil bulat. [photo] boleh URL server atau path file lokal; bila kosong/gagal dimuat,
 * tampil inisial nama.
 */
@Composable
fun ProfileAvatar(
    photo: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    ring: Boolean = false
) {
    val base = modifier.size(size).clip(CircleShape)
    val framed = if (ring) base.border(BorderStroke(3.dp, White), CircleShape) else base
    if (photo.isNullOrBlank()) {
        InitialsAvatar(name, modifier, size)
        return
    }
    SubcomposeAsyncImage(
        model = photoModel(photo),
        contentDescription = "Foto profil $name",
        contentScale = ContentScale.Crop,
        modifier = framed,
        error = { InitialsAvatar(name, Modifier.fillMaxSize(), size) },
        loading = { Box(Modifier.fillMaxSize().background(Green50)) }
    )
}
