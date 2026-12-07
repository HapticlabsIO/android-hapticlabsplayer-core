package io.hapticlabs.hapticlabsplayer.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Stands in for `android.os.DynamicEffect` */
internal class FakeDynamicEffect(val heJson: String) {
    companion object {
        /** Like the engine's, returns none for what it can't parse */
        @JvmStatic
        fun create(heJson: String): FakeDynamicEffect? = if (heJson.isEmpty()) null else FakeDynamicEffect(heJson)
    }
}

/** Stands in for `android.os.HapticPlayer`, keeping what it's called with */
internal class FakeHapticPlayer(val effect: FakeDynamicEffect) {
    /** The arguments of each call of `start` */
    val startArguments = mutableListOf<List<Int>>()
    var isStopped = false

    fun start() {
        startArguments += emptyList<Int>()
    }

    fun start(loops: Int, interval: Int, amplitude: Int) {
        startArguments += listOf(loops, interval, amplitude)
    }

    fun stop() {
        isStopped = true
    }

    companion object {
        @JvmStatic
        fun getVersion(): String = "2.0"
    }
}

private val VendorHaptics.Effect.fake: FakeDynamicEffect
    get() = when (val effect = instance) {
        is FakeDynamicEffect -> effect
        else -> throw AssertionError("Not a FakeDynamicEffect: $effect")
    }

private val VendorHaptics.Player.fake: FakeHapticPlayer
    get() = when (val player = instance) {
        is FakeHapticPlayer -> player
        else -> throw AssertionError("Not a FakeHapticPlayer: $player")
    }

@RunWith(AndroidJUnit4::class)
class VendorHapticsTest {

    private val vendorHaptics = VendorHaptics(FakeDynamicEffect::class.java, FakeHapticPlayer::class.java)

    private fun newPlayer(): VendorHaptics.Player =
        vendorHaptics.newPlayer(requireNotNull(vendorHaptics.createEffect("{}")))

    @Test
    fun version_isWhatTheEngineSays() {
        assertEquals(2, vendorHaptics.version)
    }

    @Test
    fun createEffect_parsesTheHeJsonWithTheEngine() {
        val effect = requireNotNull(vendorHaptics.createEffect("{}"))

        assertEquals("{}", effect.fake.heJson)
    }

    @Test
    fun createEffect_engineReturningNone_isNull() {
        assertNull(vendorHaptics.createEffect(""))
    }

    @Test
    fun newPlayer_playsTheEffect() {
        val effect = requireNotNull(vendorHaptics.createEffect("{}"))

        assertSame(effect.instance, vendorHaptics.newPlayer(effect).fake.effect)
    }

    @Test
    fun start_callsTheStartTakingAsManyInts() {
        val player = newPlayer()

        vendorHaptics.start(player)
        vendorHaptics.start(player, 1, 0, 255)

        assertEquals(listOf(emptyList(), listOf(1, 0, 255)), player.fake.startArguments)
    }

    @Test
    fun stop_stopsThePlayer() {
        val player = newPlayer()

        vendorHaptics.stop(player)

        assertTrue(player.fake.isStopped)
    }

    @Test
    fun attempt_engineLackingWhatItCalls_isNull() {
        val player = newPlayer()

        // The engine has no start taking 2 ints
        assertNull(vendorHaptics.attempt("start") { start(player, 1, 0) })
    }
}
