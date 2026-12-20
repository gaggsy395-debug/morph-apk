package com.example.playback.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.MorphApplication
import com.example.data.network.MorphHttpClient
import com.example.playback.tracking.EchoListeningTracker
import com.example.playback.visualizer.AudioAnalyzerSink
import com.example.playback.visualizer.AudioSpectrumBus

@OptIn(UnstableApi::class)
class MorphPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var echoTracker: EchoListeningTracker? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as MorphApplication

        val analyzerSink = AudioAnalyzerSink()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(analyzerSink)))
                    .build()
            }
        }

        // Hybrid data source: resolves stable provider URIs (audius://, subsonic://) on Media3's
        // background loader thread while passing local content:// URIs through unchanged.
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(MorphHttpClient.USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(false)

        val baseDataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec: DataSpec ->
            val rawUri = dataSpec.uri.toString()
            if (rawUri.startsWith("audius://") || rawUri.startsWith("subsonic://")) {
                val resolvedUrl = app.playbackSourceResolver.resolveBlocking(rawUri)
                dataSpec.buildUpon()
                    .setUri(Uri.parse(resolvedUrl))
                    .build()
            } else {
                dataSpec
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(resolvingFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    AudioSpectrumBus.clear()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("MorphPlaybackService", "Playback error: ${error.errorCodeName}", error)
                AudioSpectrumBus.clear()
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        echoTracker = EchoListeningTracker(
            player = player,
            echoDao = app.database.echoDao(),
            settingsDataStore = app.settingsDataStore
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        AudioSpectrumBus.clear()
        echoTracker?.release()
        echoTracker = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
