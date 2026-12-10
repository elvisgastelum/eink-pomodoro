package com.elvisgastelum.einkpomodoro.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.elvisgastelum.einkpomodoro.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Plays the session-end chime, behind an interface so tests can fake it. */
interface ChimePlayer {
    suspend fun play()
}

/** [ChimePlayer] that plays R.raw.session_end_chime through a MediaPlayer. */
class SystemChimePlayer(context: Context) : ChimePlayer {

    private val context: Context = context.applicationContext ?: context

    /** Suspends until the chime finishes or [TIMEOUT_MS] passes; always releases the player. */
    override suspend fun play() {
        var player: MediaPlayer? = null
        try {
            val done = CompletableDeferred<Unit>()
            val created = MediaPlayer.create(context, R.raw.session_end_chime, AUDIO_ATTRIBUTES, 0)
            if (created == null) {
                Log.w(TAG, "Could not create the chime player")
                return
            }
            player = created
            created.setOnCompletionListener { done.complete(Unit) }
            created.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Chime playback error $what/$extra")
                done.complete(Unit)
                true
            }
            created.start()
            withTimeoutOrNull(TIMEOUT_MS) { done.await() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Playing the chime failed", e)
        } finally {
            try {
                player?.release()
            } catch (e: Exception) {
                Log.w(TAG, "Releasing the chime player failed", e)
            }
        }
    }

    companion object {
        /** A short event sound, not music: follows the notification volume. */
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        private const val TIMEOUT_MS = 3_000L
        private const val TAG = "SystemChimePlayer"
    }
}
