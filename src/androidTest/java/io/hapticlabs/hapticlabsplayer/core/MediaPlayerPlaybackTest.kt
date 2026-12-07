package io.hapticlabs.hapticlabsplayer.core

import android.media.MediaPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MediaPlayerPlaybackTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val audioFile = silentWav(instrumentation.targetContext, "mediaPlayerPlaybackTest.wav", 2000)

    /**
     * @param player Plays the playback, created for [file] unless passed
     * @return What preparing a playback of [file] from [startPosition] reported
     */
    private fun prepare(
        file: File,
        startPosition: Long,
        durationScale: Float = 1f,
        loops: Boolean = false,
        player: MediaPlayer = MediaPlayer()
    ): MediaPlayerPlayback? {
        val latch = CountDownLatch(1)
        var prepared: MediaPlayerPlayback? = null
        instrumentation.runOnMainSync {
            player.setDataSource(file.absolutePath)
            MediaPlayerPlayback.prepare(listOf(player), startPosition, durationScale, loops) {
                prepared = it
                latch.countDown()
            }
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        return prepared
    }

    @Test
    fun isHeard_rightAfterStarting_isFalse() {
        val playback = requireNotNull(prepare(audioFile, 0))
        var isHeard = true

        instrumentation.runOnMainSync {
            playback.start()
            isHeard = playback.isHeard
        }

        playback.stop()
        assertFalse(isHeard)
    }

    @Test
    fun isHeard_fromAStartPosition_becomesTrueOnceItPlays() {
        val playback = requireNotNull(prepare(audioFile, 500))

        instrumentation.runOnMainSync { playback.start() }

        assertTrue(becomesTrueWithin(1000) { playback.isHeard })
        playback.stop()
    }

    @Test
    fun isHeard_fromBeyondTheEnd_becomesTrue() {
        val playback = requireNotNull(prepare(audioFile, 5000))

        instrumentation.runOnMainSync { playback.start() }

        assertTrue(becomesTrueWithin(1000) { playback.isHeard })
        playback.stop()
    }

    @Test
    fun start_withADurationScale_playsAtTheSpeedItScales() {
        // Long enough to still play after settling and measuring at twice the speed
        val longFile = silentWav(instrumentation.targetContext, "mediaPlayerPlaybackTestLong.wav", 4000)
        val player = MediaPlayer()
        val playback = requireNotNull(prepare(longFile, 0, durationScale = 0.5f, player = player))
        instrumentation.runOnMainSync { playback.start() }
        assertTrue(becomesTrueWithin(1000) { playback.isHeard })
        // Its position jumps back once, some 200 ms after it starts moving
        Thread.sleep(400)

        var heardPosition = 0
        instrumentation.runOnMainSync { heardPosition = player.currentPosition }
        Thread.sleep(500)
        var laterPosition = 0
        instrumentation.runOnMainSync { laterPosition = player.currentPosition }

        playback.stop()
        // Twice as fast
        assertEquals(1000.0, (laterPosition - heardPosition).toDouble(), 150.0)
    }

    @Test
    fun prepare_loopingFromBeyondTheEnd_startsWhereTheLoopIsByThen() {
        val player = MediaPlayer()
        val playback = requireNotNull(prepare(audioFile, 4500, loops = true, player = player))

        var position = 0
        instrumentation.runOnMainSync { position = player.currentPosition }

        playback.stop()
        // Two rounds of 2000 ms played before
        assertEquals(500.0, position.toDouble(), 50.0)
    }

    @Test
    fun start_looping_playsOnBeyondTheEnd() {
        val shortFile = silentWav(instrumentation.targetContext, "mediaPlayerPlaybackTestLoop.wav", 300)
        val player = MediaPlayer()
        val playback = requireNotNull(prepare(shortFile, 0, loops = true, player = player))

        instrumentation.runOnMainSync { playback.start() }
        Thread.sleep(1000)
        var isPlaying = false
        instrumentation.runOnMainSync { isPlaying = player.isPlaying }

        playback.stop()
        assertTrue(isPlaying)
    }

    @Test
    fun isHeard_loopingOnFromRightBeforeTheEnd_isTrue() {
        // Long enough for MediaPlayers to report where it is, which they barely do for 300 ms files
        val file = silentWav(instrumentation.targetContext, "mediaPlayerPlaybackTestLoopEnd.wav", 1000)
        val playback = requireNotNull(prepare(file, 995, loops = true))

        instrumentation.runOnMainSync { playback.start() }
        // Heard and started anew by then. Its position stays where it started until then, and
        // after that is before it
        Thread.sleep(700)
        var isHeard = false
        instrumentation.runOnMainSync { isHeard = playback.isHeard }

        playback.stop()
        assertTrue(isHeard)
    }

    @Test
    fun start_notLooping_endsAtTheEnd() {
        val shortFile = silentWav(instrumentation.targetContext, "mediaPlayerPlaybackTestEnd.wav", 300)
        val playback = requireNotNull(prepare(shortFile, 0))

        instrumentation.runOnMainSync { playback.start() }
        Thread.sleep(1000)

        // Released at the end, which counts as heard
        assertTrue(playback.isHeard)
        playback.stop()
    }

    @Test
    fun prepare_unreadableFile_reportsNoPlayback() {
        val unreadableFile = File(instrumentation.targetContext.cacheDir, "unreadable.wav").apply {
            writeText("not audio")
        }

        assertNull(prepare(unreadableFile, 0))
    }
}
