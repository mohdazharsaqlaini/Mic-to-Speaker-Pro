package com.azharprojects.mictospeakerpro

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WavRecordingManager(private val context: Context) {

    private var outputStream: FileOutputStream? = null
    private var currentFile: File? = null
    private var totalAudioBytes: Long = 0

    fun getRecordingsDir(): File {
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun startRecording(sampleRate: Int = 48000): File? {
        stopRecording()
        return try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val file = File(getRecordingsDir(), "MicSession_$timestamp.wav")
            val fos = FileOutputStream(file)

            // Write 44-byte placeholder WAV header
            fos.write(ByteArray(44))

            currentFile = file
            outputStream = fos
            totalAudioBytes = 0
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun writeSamples(shortBuffer: ShortArray, count: Int) {
        val fos = outputStream ?: return
        try {
            val byteBuffer = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                byteBuffer.putShort(shortBuffer[i])
            }
            val bytes = byteBuffer.array()
            fos.write(bytes)
            totalAudioBytes += bytes.size
        } catch (_: Exception) {
        }
    }

    fun stopRecording(sampleRate: Int = 48000) {
        val file = currentFile
        val fos = outputStream
        outputStream = null
        currentFile = null

        if (fos != null && file != null) {
            try {
                fos.flush()
                fos.close()

                // If recording was empty or too short (< 0.2s), remove it
                if (totalAudioBytes < 16000) {
                    file.delete()
                } else {
                    writeWavHeader(file, totalAudioBytes, sampleRate, 1, 16)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = (sampleRate * channels * bitsPerSample / 8).toLong()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)

        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen.toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // Subchunk1Size for PCM
        header.putShort(1) // PCM = 1
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate.toInt())
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalAudioLen.toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header.array())
        }
    }

    fun getAllRecordings(): List<File> {
        return getRecordingsDir()
            .listFiles { f -> f.isFile && f.name.endsWith(".wav") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun renameRecording(file: File, newBaseName: String): Boolean {
        val cleanName = newBaseName.trim().replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
        if (cleanName.isEmpty()) return false
        val target = File(getRecordingsDir(), "$cleanName.wav")
        if (target.exists()) return false
        return file.renameTo(target)
    }

    fun exportToGallery(file: File): Boolean {
        return try {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_MUSIC + "/MicToSpeakerPro"
                    )
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return false

            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun shareRecording(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Recording"))
    }
}
