package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.EqraliDatabase
import com.example.data.local.ReaderPreferences
import com.example.data.repository.LibraryRepository
import com.example.service.TtsManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(application: Application) {
    private val database: EqraliDatabase = EqraliDatabase.getInstance(application)
    val preferences: ReaderPreferences = ReaderPreferences(application)
    val repository: LibraryRepository = LibraryRepository(
        context = application,
        documentDao = database.documentDao(),
        bookmarkDao = database.bookmarkDao()
    )
    val ttsManager: TtsManager = TtsManager(application, repository)
}

class EqraliApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        createNotificationChannels()
        container = AppContainer(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val playbackChannel = NotificationChannel(
                CHANNEL_PLAYBACK,
                getString(R.string.notif_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "التحكم في قراءة الكتب والعرائض صوتياً"
            }

            val floatingChannel = NotificationChannel(
                CHANNEL_FLOATING,
                getString(R.string.notif_channel_floating),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إظهار الزر العائم لقراءة الشاشة"
            }

            manager.createNotificationChannel(playbackChannel)
            manager.createNotificationChannel(floatingChannel)
        }
    }

    companion object {
        const val CHANNEL_PLAYBACK = "eqrali_playback_channel"
        const val CHANNEL_FLOATING = "eqrali_floating_channel"
    }
}
