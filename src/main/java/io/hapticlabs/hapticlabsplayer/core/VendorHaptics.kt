package io.hapticlabs.hapticlabsplayer.core

import android.util.Log
import java.lang.reflect.InvocationTargetException

/**
 * The haptics engine some Android builds ship in the OS for IEEE 2861.3, such as Xiaomi's:
 * `android.os.DynamicEffect`, haptics parsed from "HE" JSON, and `android.os.HapticPlayer`, which
 * plays them. It plays amplitude and frequency curves, also on vibrators that don't play envelope
 * effects.
 *
 * It's reached by reflection, as the Android SDK doesn't have it. What it's called with is passed
 * on as it is, and what it throws is thrown wrapped in an [InvocationTargetException]. It isn't
 * documented, so [attempt] what relies on it.
 */
class VendorHaptics internal constructor(
    /** `android.os.DynamicEffect` */
    val dynamicEffect: Class<*>,
    /** `android.os.HapticPlayer` */
    val hapticPlayer: Class<*>
) {
    /** An effect of the engine, which a [Player] plays */
    class Effect internal constructor(
        /** The `android.os.DynamicEffect`, to call what [VendorHaptics] doesn't */
        val instance: Any
    ) {
        override fun toString(): String = instance.toString()
    }

    /** A player of an [Effect] */
    class Player internal constructor(
        /** The `android.os.HapticPlayer`, to call what [VendorHaptics] doesn't */
        val instance: Any
    ) {
        override fun toString(): String = instance.toString()
    }

    private val createMethod = dynamicEffect.getMethod("create", String::class.java)
    private val playerConstructor = hapticPlayer.getConstructor(dynamicEffect)
    private val startMethod = hapticPlayer.getMethod("start")
    private val stopMethod = hapticPlayer.getMethod("stop")

    /**
     * The version of the format the engine says it plays, such as 2 for "2.0". 1, the version of
     * the standard, if it doesn't say
     */
    val version: Int = heVersionOf(attempt("tell its version") { hapticPlayer.getMethod("getVersion").invoke(null) })

    /** @return Whether the engine says it plays on this device */
    fun isAvailable(): Boolean = hapticPlayer.getMethod("isAvailable").invoke(null) == true

    /** @return The effect of [heJson], or null if the engine returns none */
    fun createEffect(heJson: String): Effect? = createMethod.invoke(null, heJson)?.let(::Effect)

    /** @return A player of [effect] */
    fun newPlayer(effect: Effect): Player = Player(playerConstructor.newInstance(effect.instance))

    /**
     * Plays the effect of [player] instead of the one playing. With [arguments], calls the `start`
     * that takes as many ints: the loops, their interval and the amplitude up to 255, and the
     * frequency up to 100.
     */
    fun start(player: Player, vararg arguments: Int) {
        if (arguments.isEmpty()) {
            startMethod.invoke(player.instance)
        } else {
            val parameterTypes = Array(arguments.size) { Int::class.javaPrimitiveType }
            hapticPlayer.getMethod("start", *parameterTypes).invoke(player.instance, *arguments.toTypedArray())
        }
    }

    /** Stops what the app plays on the engine, whichever player started it */
    fun stop(player: Player) {
        stopMethod.invoke(player.instance)
    }

    /**
     * @param what What [call] does, for the log
     * @return What [call] returns, or null if the engine throws or lacks what it calls
     */
    fun <T> attempt(what: String, call: VendorHaptics.() -> T): T? =
        try {
            call()
        } catch (e: ReflectiveOperationException) {
            // What the engine threw, rather than the wrapper of reflection
            Log.w(TAG, "The vendor haptics engine failed to $what", e.cause ?: e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The vendor haptics engine failed to $what", e)
            null
        } catch (e: LinkageError) {
            Log.w(TAG, "The vendor haptics engine failed to $what", e)
            null
        }

    companion object {
        private const val TAG = "VendorHaptics"
        const val DYNAMIC_EFFECT = "android.os.DynamicEffect"
        const val HAPTIC_PLAYER = "android.os.HapticPlayer"

        /** @return The engine if the OS has it, whether or not it says it plays on this device */
        fun load(): VendorHaptics? =
            try {
                VendorHaptics(Class.forName(DYNAMIC_EFFECT), Class.forName(HAPTIC_PLAYER))
            } catch (_: ReflectiveOperationException) {
                null
            } catch (_: LinkageError) {
                null
            }

        /** @return The engine if the OS has it and it says it plays on this device */
        fun loadIfAvailable(): VendorHaptics? = load()?.takeIf { it.attempt("tell whether it's available") { isAvailable() } == true }
    }
}

/**
 * @param versionText What `HapticPlayer.getVersion()` returned, such as "2.0"
 * @return The version of the format that tells of, 1 if it tells of none
 */
internal fun heVersionOf(versionText: Any?): Int =
    if (versionText is String) versionText.substringBefore('.').trim().toIntOrNull() ?: 1 else 1
