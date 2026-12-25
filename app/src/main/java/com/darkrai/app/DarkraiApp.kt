package com.darkrai.app

import android.app.Application
import com.darkrai.app.data.DarkraiRepository
import com.darkrai.app.data.local.AppSettingsStore
import com.darkrai.app.data.local.DarkraiDatabase
import com.darkrai.app.media.AudioExtractor
import com.darkrai.app.media.LogoRenderer
import com.darkrai.app.media.VideoTransformerEngine
import com.darkrai.app.network.AccountImporter
import com.darkrai.app.network.GeminiClient
import com.darkrai.app.network.GoogleAuthAndDriveApi
import com.darkrai.app.network.GroqWhisperClient
import com.darkrai.app.network.MetaAndCloudinaryClient
import com.darkrai.app.network.YouTubeApiClient
import com.darkrai.app.security.EncryptedVault
import com.darkrai.app.work.PipelineNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

    val accountImporter = AccountImporter(
        dao = db.dao(),
        repository = repository,
        vault = vault,
        googleDriveApi = googleDriveApi
    )
}

class DarkraiApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PipelineNotification.ensureChannel(this)
        container = AppContainer(this)
        watchLogins()
    }

    /**
     * After a real Google or Facebook login the tokens land in the vault.
     * This watches for that and adds the matching YouTube channel, Facebook pages
     * and Instagram accounts, so the user does not have to copy IDs by hand.
     */
    private fun watchLogins() {
        appScope.launch {
            container.vault.snapshot
                .map { snap -> snap.metaUserToken.isNotBlank() to snap.isGoogleConnected }
                .distinctUntilChanged()
                .collect { (hasMeta, hasGoogle) ->
                    if (!hasMeta && !hasGoogle) return@collect
                    delay(1_500)
                    container.accountImporter.syncFromLogins()
                }
        }
    }
}
