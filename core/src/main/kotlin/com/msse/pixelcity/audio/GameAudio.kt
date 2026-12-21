package com.msse.pixelcity.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.Disposable
import kotlin.math.min

/**
 * All game audio. Sounds are synthesised by tools/make_sound.py, so the whole
 * set is a few hundred kilobytes.
 *
 * The engine is one looping sound whose pitch and volume follow the car's
 * speed; footsteps fire on the walk cycle; the horn and crash fire on impact.
 */
class GameAudio : Disposable {

    private var engine: Sound? = null
    private var step: Sound? = null
    private var horn: Sound? = null
    private var click: Sound? = null
    private var crash: Sound? = null
    private var ambient: Sound? = null
    private var siren: Sound? = null

    private var engineId = -1L
    private var ambientId = -1L
    private var sirenId = -1L
    private var lastStepFrame = -1

    var muted = false
        private set

    fun load() {
        engine = sound("audio/engine.wav")
        step = sound("audio/step.wav")
        horn = sound("audio/horn.wav")
        click = sound("audio/click.wav")
        crash = sound("audio/crash.wav")
        ambient = sound("audio/ambient.wav")
        siren = sound("audio/siren.wav")
        ambientId = ambient?.loop(0.25f) ?: -1L
    }

    private fun sound(path: String): Sound? = try {
        Gdx.audio.newSound(Gdx.files.internal(path))
    } catch (e: Exception) {
        Gdx.app.log("Audio", "missing $path")
        null
    }

    fun toggleMute() {
        muted = !muted
        if (muted) {
            engine?.stop()
            engineId = -1L
            ambient?.stop(ambientId)
            ambientId = -1L
            siren?.stop(sirenId)
            sirenId = -1L
        } else {
            ambientId = ambient?.loop(0.25f) ?: -1L
        }
    }

    /**
     * The police siren: silent when no police car is near, louder as they close
     * in, and the pitch rises a little with the wanted level.
     */
    fun updateSiren(nearestPolice: Float, wantedLevel: Int) {
        val s = siren ?: return
        if (muted || wantedLevel <= 0 || nearestPolice > 900f) {
            if (sirenId != -1L) {
                s.stop(sirenId)
                sirenId = -1L
            }
            return
        }
        val near = 1f - (nearestPolice / 900f).coerceIn(0f, 1f)
        val volume = 0.10f + near * 0.55f
        val pitch = 0.92f + min(0.25f, wantedLevel * 0.045f)
        if (sirenId == -1L) {
            sirenId = s.loop(volume, pitch, 0f)
        } else {
            s.setVolume(sirenId, volume)
            s.setPitch(sirenId, pitch)
        }
    }

    /** Called every frame while driving; [speed] is world units per second. */
    fun updateEngine(driving: Boolean, speed: Float) {
        if (muted) return
        val s = engine ?: return
        if (!driving) {
            if (engineId != -1L) {
                s.stop(engineId)
                engineId = -1L
            }
            return
        }
        val pitch = (0.75f + (speed / 190f) * 0.85f).coerceIn(0.6f, 1.7f)
        val volume = (0.18f + (speed / 190f) * 0.35f).coerceIn(0.12f, 0.55f)
        if (engineId == -1L) {
            engineId = s.loop(volume, pitch, 0f)
        } else {
            s.setPitch(engineId, pitch)
            s.setVolume(engineId, volume)
        }
    }

    /** Plays a footstep whenever the walk cycle moves to a new frame. */
    fun footstep(frame: Int) {
        if (muted) return
        if (frame == lastStepFrame) return
        lastStepFrame = frame
        if (frame == 0) step?.play(0.25f, 0.9f + (Math.random() * 0.2f).toFloat(), 0f)
    }

    fun horn() {
        if (muted) return
        horn?.play(0.45f)
    }

    fun click() {
        if (muted) return
        click?.play(0.4f)
    }

    fun impact() {
        if (muted) return
        crash?.play(0.5f)
    }

    override fun dispose() {
        siren?.stop()
        engine?.dispose()
        step?.dispose()
        horn?.dispose()
        click?.dispose()
        crash?.dispose()
        ambient?.dispose()
    }
}
