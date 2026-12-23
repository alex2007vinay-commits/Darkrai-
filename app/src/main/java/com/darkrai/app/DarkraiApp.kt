package com.darkrai.app

import android.app.Application
import com.darkrai.app.data.DarkraiRepository
import com.darkrai.app.data.local.AppSettingsStore
import com.darkrai.app.data.local.DarkraiDatabase
import com.darkrai.app.media.AudioExtractor
import com.darkrai.app.media.LogoRenderer
import com.darkrai.app.media.VideoTransformerEngine
import com.darkrai.app.network.GeminiClient
import com.darkrai.app.network.GoogleAuthAndDriveApi
import com.darkrai.app.network.GroqWhisperClient
import com.darkrai.app.network.MetaAndCloudinaryClient
import com.darkrai.app.network.YouTubeApiClient
import com.darkrai.app.security.EncryptedVault
import com.darkrai.app.work.PipelineNotification

class AppContainer(app: Application) {
    val vault = EncryptedVault(app)
    val db = DarkraiDatabase.getInstance(app)
    val settingsStore = AppSettingsStore(app)
    val videoEngine = VideoTransformerEngine(app)
    val audioExtractor = AudioExtractor(app)
    val logoRenderer = LogoRenderer(app)
    val googleDriveApi = GoogleAuthAndDriveApi(vault)
    val geminiClient = GeminiClient(vault)
    val groqClient = GroqWhisperClient(vault)
    val youtubeApi = YouTubeApiClient()
    val metaApi = MetaAndCloudinaryClient()

    val repository = DarkraiRepository(
        context = app,
        dao = db.dao(),
        vault = vault,
        settingsStore = settingsStore,
        logoRenderer = logoRenderer,
        googleDriveApi = googleDriveApi,
        youtubeApi = youtubeApi,
        metaApi = metaApi
    )
}

class DarkraiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PipelineNotification.ensureChannel(this)
        container = AppContainer(this)
    }
}
