package com.ytmusic.app.utils

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.ytmusic.app.data.db.SongDao
import com.ytmusic.app.data.model.DownloadStatus
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

class DownloadManagerHelper(
    private val context: Context,
    private val repository: MusicRepository,
    private val songDao: SongDao
) {
    private val workManager = WorkManager.getInstance(context)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun downloadSong(
        song: Song,
        onProgress: (Int?) -> Unit = {}
    ): Boolean {
        return withContext(Dispatchers.IO) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(DownloadWorker.KEY_SONG_JSON to json.encodeToString(song)))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .addTag(tagFor(song.videoId))
                .build()

            workManager.enqueueUniqueWork(workNameFor(song.videoId), ExistingWorkPolicy.REPLACE, request).result.get()
            onProgress(null)

            var finished = false
            var success = false
            while (!finished) {
                val info = workManager.getWorkInfoById(request.id).get()
                val progress = info?.progress?.getInt(DownloadWorker.KEY_PROGRESS, -1)?.takeIf { it >= 0 }
                if (progress != null) onProgress(progress)

                when (info?.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        onProgress(100)
                        success = true
                        finished = true
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        onProgress(0)
                        finished = true
                    }
                    null -> finished = true
                    else -> delay(500)
                }
            }
            success
        }
    }

    fun observeDownloadStatus(videoId: String): Flow<DownloadStatus> = flow {
        while (true) {
            val infos = withContext(Dispatchers.IO) {
                workManager.getWorkInfosByTag(tagFor(videoId)).get()
            }
            val running = infos.firstOrNull { !it.state.isFinished }
            if (running == null) {
                val song = withContext(Dispatchers.IO) { songDao.getSong(videoId) }
                if (song?.isDownloaded == true && !song.localFilePath.isNullOrBlank()) {
                    emit(DownloadStatus.Completed(song.localFilePath))
                } else {
                    emit(DownloadStatus.Idle)
                }
            } else {
                val progress = running.progress.getInt(DownloadWorker.KEY_PROGRESS, -1).takeIf { it >= 0 }
                emit(
                    when (running.state) {
                        WorkInfo.State.ENQUEUED -> DownloadStatus.Queued
                        WorkInfo.State.RUNNING -> DownloadStatus.Running(progress)
                        else -> DownloadStatus.Idle
                    }
                )
            }
            delay(1_000)
        }
    }

    suspend fun removeDownload(song: Song) {
        withContext(Dispatchers.IO) {
            workManager.cancelUniqueWork(workNameFor(song.videoId)).result.get()
            repository.invalidateStreamUrl(song.videoId)
            val downloadDir = File(context.filesDir, DownloadWorker.DOWNLOAD_DIR)
            val audioFile = File(downloadDir, "${song.videoId}.audio")
            val legacyFile = File(downloadDir, "${song.videoId}.m4a")
            val partFile = File(downloadDir, "${song.videoId}.part")
            if (audioFile.exists()) audioFile.delete()
            if (legacyFile.exists()) legacyFile.delete()
            if (partFile.exists()) partFile.delete()
            songDao.updateDownloadStatus(song.videoId, false, null)
        }
    }

    private fun workNameFor(videoId: String): String = "download_$videoId"
    private fun tagFor(videoId: String): String = "download_tag_$videoId"
}
