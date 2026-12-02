package com.kostku.app.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Memeriksa foto profil penghuni dengan ML Kit Face Detection (berjalan di HP, tanpa internet).
 * Foto hanya diterima bila berisi TEPAT SATU wajah yang cukup besar, menghadap ke depan, dan mata terbuka.
 * Jika lolos, foto dipotong persegi di sekitar wajah lalu disimpan ulang (maks. 720 px) siap diunggah.
 */
object FaceCheck {

    sealed class Result {
        /** [path] = file JPEG hasil potongan, siap diunggah. */
        data class Ok(val path: String) : Result()
        data class Rejected(val reason: String) : Result()
    }

    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.15f)
                .build()
        )
    }

    suspend fun check(path: String): Result {
        val bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
            ?: return Result.Rejected("Foto tidak dapat dibaca. Coba foto lain.")
        val faces = try {
            detect(bitmap)
        } catch (e: Exception) {
            return Result.Rejected("Pemeriksaan wajah gagal dijalankan. Coba lagi.")
        }
        val reason = rejectReason(faces, bitmap.width, bitmap.height)
        if (reason != null) return Result.Rejected(reason)
        val out = withContext(Dispatchers.IO) { cropAround(bitmap, faces.first(), path) }
            ?: return Result.Rejected("Foto gagal disiapkan. Coba lagi.")
        return Result.Ok(out)
    }

    private suspend fun detect(bitmap: Bitmap): List<Face> = suspendCancellableCoroutine { cont ->
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
            .addOnFailureListener { e -> if (cont.isActive) cont.resumeWith(kotlin.Result.failure(e)) }
    }

    private fun rejectReason(faces: List<Face>, width: Int, height: Int): String? {
        if (faces.isEmpty()) return "Wajah tidak terdeteksi. Gunakan foto wajah Anda sendiri, menghadap kamera, dengan cahaya cukup."
        if (faces.size > 1) return "Terdeteksi lebih dari satu wajah. Gunakan foto yang hanya berisi wajah Anda."
        val face = faces.first()
        val box = face.boundingBox
        val ratio = box.width().toFloat() / min(width, height)
        if (ratio < 0.20f) return "Wajah terlalu kecil. Dekatkan kamera sampai wajah memenuhi lingkaran."
        if (abs(face.headEulerAngleY) > 25f || abs(face.headEulerAngleZ) > 20f) {
            return "Wajah harus menghadap lurus ke kamera."
        }
        val left = face.leftEyeOpenProbability
        val right = face.rightEyeOpenProbability
        if (left != null && right != null && left < 0.3f && right < 0.3f) {
            return "Mata terlihat tertutup. Buka mata dan coba lagi."
        }
        return null
    }

    /** Potong persegi dengan wajah di tengah (ruang ±80% di sekeliling wajah), skala maks. 720 px. */
    private fun cropAround(bitmap: Bitmap, face: Face, sourcePath: String): String? = runCatching {
        val box = face.boundingBox
        val side = min((max(box.width(), box.height()) * 1.8f).roundToInt(), min(bitmap.width, bitmap.height))
        val cx = box.centerX()
        val cy = box.centerY()
        val left = (cx - side / 2).coerceIn(0, bitmap.width - side)
        val top = (cy - side / 2).coerceIn(0, bitmap.height - side)
        var cropped = Bitmap.createBitmap(bitmap, left, top, side, side)
        if (side > 720) cropped = Bitmap.createScaledBitmap(cropped, 720, 720, true)
        val out = File(File(sourcePath).parentFile, "avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(out).use { cropped.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        out.absolutePath
    }.getOrNull()
}
