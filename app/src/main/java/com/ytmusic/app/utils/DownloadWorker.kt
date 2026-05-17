package com.ytmusic.app.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ytmusic.app.R
import com.ytmusic.app.data.db.SongDao
import com.ytmusic.app.data.db.SongEntity
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.model.StreamResolvePolicy
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val repository: MusicRepository by inject()
    private val songDao: SongDao by inject()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.MINUTES)
        .retryOnConnectionFailure(true)
        .build()

    override suspend fun doWork(): Result {
        val rawSong = inputData.getString(KEY_SONG_JSON) ?: return Result.failure()
        val song = runCatching { json.decodeFromString<Song>(rawSong) }.getOrElse {
            return Result.failure(workDataOf(KEY_ERROR to "Cancion invalida"))
        }

        return withContext(Dispatchers.IO) {
            try {
                createDownloadChannel()
                setForeground(createForegroundInfo(song, null, "Preparando descarga"))
                setProgress(workDataOf(KEY_PROGRESS to 0))
                songDao.upsert(SongEntity.fromSong(song))

                val downloadDir = File(applicationContext.filesDir, DOWNLOAD_DIR)
                if (!downloadDir.exists()) downloadDir.mkdirs()
                val finalFile = File(downloadDir, "${song.videoId}.audio")
                val partFile = File(downloadDir, "${song.videoId}.part")

                if (finalFile.exists() && finalFile.length() > 0L) {
                    songDao.updateDownloadStatus(song.videoId, true, finalFile.absolutePath)
                    setProgress(workDataOf(KEY_PROGRESS to 100))
                    setForeground(createForegroundInfo(song, 100, "Descarga completa"))
                    return@withContext Result.success(workDataOf(KEY_PATH to finalFile.absolutePath))
                }

                val streamResult = repository.getStreamUrl(song.videoId, StreamResolvePolicy.Download)
                if (streamResult !is com.ytmusic.app.data.model.Result.Success) {
                    return@withContext retryOrFail("No se pudo obtener el audio")
                }

                val url = streamResult.data
                if (url.startsWith("file:")) {
                    val path = Uri.parse(url).path
                    if (!path.isNullOrBlank()) {
                        songDao.updateDownloadStatus(song.videoId, true, path)
                        setProgress(workDataOf(KEY_PROGRESS to 100))
                        return@withContext Result.success(workDataOf(KEY_PATH to path))
                    }
                    return@withContext retryOrFail("Archivo local invalido")
                }

                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .header("Referer", "https://music.youtube.com/")
                if (existingBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                }

                client.newCall(requestBuilder.build()).execute().use { response ->
                    if (response.code == 403 || response.code == 410) {
                        repository.invalidateStreamUrl(song.videoId)
                        return@withContext retryOrFail("El stream expiro")
                    }
                    if (existingBytes > 0L && response.code == 200) {
                        partFile.delete()
                        existingBytes = 0L
                    }
                    if (!response.isSuccessful || (existingBytes > 0L && response.code != 206)) {
                        Log.e("DownloadWorker", "HTTP ${response.code} for ${song.videoId}")
                        return@withContext retryOrFail("Error HTTP ${response.code}")
                    }

                    val body = response.body ?: return@withContext retryOrFail("Respuesta vacia")
                    val remainingBytes = body.contentLength()
                    val totalBytes = if (remainingBytes > 0L) existingBytes + remainingBytes else -1L
                    val buffer = ByteArray(1024 * 1024)
                    var downloadedBytes = existingBytes
                    var lastProgress = -1
                    var lastNotificationProgress = -1

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, existingBytes > 0L).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                if (totalBytes > 0L) {
                                    val progress = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    if (progress != lastProgress) {
                                        lastProgress = progress
                                        setProgress(workDataOf(KEY_PROGRESS to progress))
                                    }
                                    if (progress == 100 || progress - lastNotificationProgress >= 5) {
                                        lastNotificationProgress = progress
                                        setForeground(createForegroundInfo(song, progress, "$progress% descargado"))
                                    }
                                } else if (downloadedBytes % (768 * 1024L) < buffer.size) {
                                    setForeground(createForegroundInfo(song, null, "Descargando"))
                                }
                            }
                        }
                    }
                }

                if (!partFile.exists() || partFile.length() == 0L) {
                    return@withContext retryOrFail("Archivo incompleto")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                if (!finalFile.exists() || finalFile.length() == 0L) {
                    return@withContext retryOrFail("Archivo final invalido")
                }

                songDao.updateDownloadStatus(song.videoId, true, finalFile.absolutePath)
                setProgress(workDataOf(KEY_PROGRESS to 100))
                setForeground(createForegroundInfo(song, 100, "Descarga completa"))
                Result.success(workDataOf(KEY_PATH to finalFile.absolutePath))
            } catch (it: Throwable) {
                Log.e("DownloadWorker", "Download failed for ${song.videoId}", it)
                retryOrFail("No se pudo descargar")
            }
        }
    }

    private fun retryOrFail(message: String): Result {
        return if (runAttemptCount < 3) {
            Result.retry()
        } else {
            Result.failure(workDataOf(KEY_ERROR to message))
        }
    }

    private fun createForegroundInfo(song: Song, progress: Int?, text: String): ForegroundInfo {
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(song.title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(progress != 100)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (progress == null) {
            builder.setProgress(100, 0, true)
        } else {
            builder.setProgress(100, progress, false)
        }

        return ForegroundInfo(song.videoId.hashCode(), builder.build())
    }

    private fun createDownloadChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Descargas",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progreso de descargas de musica"
                setShowBadge(false)
            }
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val DOWNLOAD_DIR = "downloads"
        const val KEY_SONG_JSON = "song_json"
        const val KEY_PROGRESS = "progress"
        const val KEY_PATH = "path"
        const val KEY_ERROR = "error"
        private const val CHANNEL_ID = "ytmusic_downloads"
    }
}
