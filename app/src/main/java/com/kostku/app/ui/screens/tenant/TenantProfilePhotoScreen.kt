package com.kostku.app.ui.screens.tenant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kostku.app.data.local.Session
import com.kostku.app.ui.components.LocalNotifier
import com.kostku.app.ui.components.NoticeBox
import com.kostku.app.ui.components.NoticeTone
import com.kostku.app.ui.components.PrimaryButton
import com.kostku.app.ui.components.ProfileAvatar
import com.kostku.app.ui.components.SecondaryButton
import com.kostku.app.ui.components.TopBarWithBack
import com.kostku.app.ui.components.rememberPhotoPicker
import com.kostku.app.ui.theme.Green100
import com.kostku.app.ui.theme.Green50
import com.kostku.app.ui.theme.Green700
import com.kostku.app.ui.theme.Ink600
import com.kostku.app.ui.theme.Ink900
import com.kostku.app.util.FaceCheck
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foto profil penghuni.
 * - [mandatory] = true: tampil setelah login bila penghuni belum punya foto (tidak bisa dilewati).
 * - [mandatory] = false: dibuka dari menu Profil untuk mengganti foto.
 * Foto hanya bisa disimpan setelah lolos pemeriksaan wajah ([FaceCheck]).
 */
@Composable
fun ProfilePhotoScreen(
    vm: TenantViewModel,
    session: Session,
    mandatory: Boolean,
    onDone: () -> Unit,
    onLogout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    val notify = LocalNotifier.current
    val scope = rememberCoroutineScope()

    // Foto yang sudah lolos pemeriksaan wajah (belum diunggah)
    var candidate by rememberSaveable { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var rejected by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val picker = rememberPhotoPicker(
        prefix = "profil",
        frontCamera = true,
        onError = { rejected = it }
    ) { path ->
        checking = true
        rejected = null
        scope.launch {
            when (val r = FaceCheck.check(path)) {
                is FaceCheck.Result.Ok -> candidate = r.path
                is FaceCheck.Result.Rejected -> rejected = r.reason
            }
            File(path).delete()
            checking = false
        }
    }
    val busy = checking || saving || picker.importing

    Column(modifier.fillMaxSize()) {
        if (!mandatory) TopBarWithBack("Foto Profil", onDone)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(if (mandatory) 36.dp else 12.dp))
            Text(
                if (mandatory) "Satu langkah lagi, ${session.name.substringBefore(' ')}" else "Ganti foto profil",
                style = MaterialTheme.typography.headlineSmall, color = Ink900, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (mandatory) "Pasang foto wajah Anda agar pengelola mudah mengenali penghuni setiap kamar."
                else "Foto baru harus menampilkan wajah Anda dengan jelas.",
                style = MaterialTheme.typography.bodyMedium, color = Ink600, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))

            // Pratinjau bulat
            Box(
                Modifier.size(196.dp).clip(CircleShape).background(Green50).border(BorderStroke(3.dp, Green100), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val shown = candidate ?: profile?.photoUrl
                when {
                    busy -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Green700)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (checking) "Memeriksa wajah…" else if (saving) "Menyimpan…" else "Menyiapkan foto…",
                            style = MaterialTheme.typography.bodySmall, color = Ink600
                        )
                    }
                    shown != null -> ProfileAvatar(shown, session.name, 196.dp)
                    else -> Icon(Icons.Outlined.Face, null, tint = Green700, modifier = Modifier.size(84.dp))
                }
            }
            Spacer(Modifier.height(20.dp))

            when {
                rejected != null -> NoticeBox("Foto belum bisa dipakai", rejected.orEmpty(), NoticeTone.DANGER)
                candidate != null -> NoticeBox("Wajah terdeteksi", "Foto sudah sesuai. Tekan Simpan untuk memakainya.", NoticeTone.INFO)
                else -> Column(Modifier.fillMaxWidth()) {
                    Tip("Wajah Anda sendiri, menghadap lurus ke kamera")
                    Tip("Cahaya cukup, wajah tidak tertutup masker atau kacamata hitam")
                    Tip("Hanya ada satu orang di dalam foto")
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val ready = candidate
            if (ready != null) {
                PrimaryButton("Simpan Foto Profil", {
                    saving = true
                    vm.uploadPhoto(ready) { r ->
                        saving = false
                        r.onSuccess {
                            candidate = null
                            notify("Foto profil tersimpan")
                            onDone()
                        }.onFailure { rejected = it.message ?: "Foto gagal diunggah. Coba lagi." }
                    }
                }, loading = saving, enabled = !busy)
                SecondaryButton("Ganti dengan foto lain", { candidate = null; rejected = null })
            } else {
                PrimaryButton("Ambil Selfie", { picker.openCamera() }, enabled = !busy)
                SecondaryButton("Pilih dari Album", { if (!busy) picker.openGallery() })
            }
            if (mandatory) {
                TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), enabled = !saving) {
                    Text("Bukan akun Anda? Keluar", color = Ink600)
                }
            }
        }
    }
}

@Composable
private fun Tip(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CheckCircle, null, tint = Green700, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink900)
    }
}
