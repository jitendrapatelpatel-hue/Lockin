package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.AmbientSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rich stereo procedural ambient soundscape engine with live volume control.
 * Supports Tide, Brain.fm, Focus@Will, Portal, MyNoise, A Soft Murmur, Lofi Girl, and Chillhop Music.
 */
object FocusAudioPlayer {
    private const val SAMPLE_RATE = 24_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var currentSound: AmbientSound = AmbientSound.OFF

    @Volatile
    private var targetVolume: Float = 0.72f

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun getVolume(): Float = targetVolume

    fun play(sound: AmbientSound) {
        if (sound == currentSound && playJob?.isActive == true) return
        stop()
        currentSound = sound
        if (sound == AmbientSound.OFF) return

        playJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(8192)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val buffer = ShortArray(2048) // 1024 stereo frames
            val rand = Random(System.nanoTime())

            // Pink & brown filter states
            var b0L = 0.0; var b1L = 0.0; var b2L = 0.0
            var b0R = 0.0; var b1R = 0.0; var b2R = 0.0
            var brownL = 0.0; var brownR = 0.0
            var lpL = 0.0; var lpR = 0.0
            var subLp = 0.0

            // Event envelopes
            var dropEnv = 0.0; var dropPan = 0.5; var dropFreq = 1200.0; var dropPhase = 0.0
            var crackleEnv = 0.0; var cracklePan = 0.5
            var thunderEnv = 0.0; var thunderPhase = 0.0

            // Harmonic / musical phases
            var sampleIndex = 0L
            var phaseA = 0.0; var phaseB = 0.0; var phaseC = 0.0; var phaseD = 0.0
            var smoothVol = targetVolume.toDouble()

            val lofiChords = arrayOf(
                doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm7
                doubleArrayOf(196.00, 246.94, 293.66, 349.23), // G7
                doubleArrayOf(130.81, 196.00, 246.94, 329.63), // Cmaj7
                doubleArrayOf(110.00, 164.81, 196.00, 261.63), // Am7
            )
            val chillhopChords = arrayOf(
                doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
                doubleArrayOf(164.81, 196.00, 246.94, 293.66), // Em7
                doubleArrayOf(146.83, 174.61, 220.00, 261.63), // Dm7
                doubleArrayOf(130.81, 164.81, 196.00, 246.94), // Cmaj7
            )
            val focusChords = arrayOf(
                doubleArrayOf(130.81, 196.00, 261.63, 392.00),
                doubleArrayOf(146.83, 220.00, 293.66, 440.00),
                doubleArrayOf(110.00, 164.81, 220.00, 329.63),
                doubleArrayOf(174.61, 261.63, 349.23, 440.00),
            )
            val lofiChordLen = (SAMPLE_RATE * 3.4).toLong()
            val beatLenLofi = (SAMPLE_RATE * 0.85).toLong()
            val chillChordLen = (SAMPLE_RATE * 2.8).toLong()
            val beatLenChill = (SAMPLE_RATE * 0.68).toLong()

            runCatching { track.play() }
            try {
                while (isActive) {
                    var i = 0
                    while (i < buffer.size) {
                        val wL = rand.nextDouble(-1.0, 1.0)
                        val wR = rand.nextDouble(-1.0, 1.0)
                        smoothVol += (targetVolume.toDouble() - smoothVol) * 0.0012

                        // Pink noise (Paul Kellet)
                        b0L = 0.99765 * b0L + wL * 0.0990460
                        b1L = 0.96300 * b1L + wL * 0.2965164
                        b2L = 0.57000 * b2L + wL * 1.0526913
                        val pinkL = (b0L + b1L + b2L + wL * 0.1848) * 0.12

                        b0R = 0.99765 * b0R + wR * 0.0990460
                        b1R = 0.96300 * b1R + wR * 0.2965164
                        b2R = 0.57000 * b2R + wR * 1.0526913
                        val pinkR = (b0R + b1R + b2R + wR * 0.1848) * 0.12

                        // Brown noise
                        brownL = ((brownL + wL * 0.025) / 1.025).coerceIn(-1.0, 1.0)
                        brownR = ((brownR + wR * 0.025) / 1.025).coerceIn(-1.0, 1.0)

                        var left = 0.0
                        var right = 0.0
                        val t = sampleIndex.toDouble() / SAMPLE_RATE

                        when (sound) {
                            AmbientSound.TIDE -> {
                                // Smooth coastal surf rolling in and receding
                                val cycle = 0.5 - 0.5 * cos(2.0 * PI * t / 9.2)
                                val wash = cycle * cycle
                                val foam = 0.02 + 0.25 * wash
                                lpL += foam * (pinkL - lpL)
                                lpR += foam * (pinkR - lpR)
                                val pan = 0.85 + 0.15 * sin(t * 0.31)
                                left = (lpL * (0.45 + 1.45 * wash) * pan + brownL * 0.30) * 0.68
                                right = (lpR * (0.45 + 1.45 * wash) * (1.85 - pan) + brownR * 0.30) * 0.68
                            }

                            AmbientSound.BRAIN_FM -> {
                                // Neural beta-modulated (15 Hz) ambient focus waves
                                val mod = 0.70 + 0.30 * sin(2.0 * PI * 15.0 * t)
                                val slow = 0.8 + 0.2 * sin(2.0 * PI * 0.12 * t)
                                phaseA += 2.0 * PI * 174.0 / SAMPLE_RATE
                                phaseB += 2.0 * PI * 189.0 / SAMPLE_RATE // 15Hz binaural beta
                                phaseC += 2.0 * PI * 87.0 / SAMPLE_RATE
                                lpL += 0.05 * (pinkL - lpL)
                                lpR += 0.05 * (pinkR - lpR)
                                left = (sin(phaseA) * 0.16 * mod + sin(phaseC) * 0.13) * slow + lpL * 0.20 * mod
                                right = (sin(phaseB) * 0.16 * mod + sin(phaseC) * 0.13) * slow + lpR * 0.20 * mod
                            }

                            AmbientSound.FOCUS_AT_WILL -> {
                                // Upbeat gentle ambient arpeggio pulse + subtle percussion
                                val idx = ((sampleIndex / (SAMPLE_RATE * 2)) % focusChords.size).toInt()
                                val stepIdx = ((sampleIndex / (SAMPLE_RATE / 4)) % 4).toInt()
                                val stepPos = (sampleIndex % (SAMPLE_RATE / 4)).toDouble() / (SAMPLE_RATE / 4)
                                val env = exp(-stepPos * 4.5) * (1.0 - exp(-stepPos * 40.0))
                                val note = focusChords[idx][stepIdx]
                                phaseA += 2.0 * PI * note / SAMPLE_RATE
                                phaseB += 2.0 * PI * (focusChords[idx][0] / 2.0) / SAMPLE_RATE
                                val pluck = sin(phaseA) * env * 0.18 + sin(phaseB) * 0.10
                                val beatPos = (sampleIndex % (SAMPLE_RATE / 2)).toDouble() / SAMPLE_RATE
                                val pulse = sin(2.0 * PI * (55.0 + 40.0 * exp(-beatPos * 20.0)) * beatPos) * exp(-beatPos * 12.0) * 0.12
                                lpL += 0.08 * (pinkL - lpL)
                                lpR += 0.08 * (pinkR - lpR)
                                left = (pluck * 0.95 + pulse + lpL * 0.22) * 0.85
                                right = (pluck * 1.05 + pulse + lpR * 0.22) * 0.85
                            }

                            AmbientSound.PORTAL -> {
                                // Mountain stream water rushing over smooth stones + open sky breeze
                                val streamL = 0.65 + 0.35 * sin(t * 0.43 + sin(t * 0.17))
                                val streamR = 0.65 + 0.35 * cos(t * 0.37 + sin(t * 0.19))
                                lpL += 0.22 * (pinkL - lpL)
                                lpR += 0.22 * (pinkR - lpR)
                                if (rand.nextInt(140) == 0) {
                                    dropEnv = rand.nextDouble(0.10, 0.28)
                                    dropPan = rand.nextDouble(0.1, 0.9)
                                    dropFreq = rand.nextDouble(800.0, 2100.0)
                                }
                                dropEnv *= 0.986
                                dropPhase += 2.0 * PI * dropFreq / SAMPLE_RATE
                                val bubble = sin(dropPhase) * dropEnv * 0.12
                                left = (lpL * streamL * 1.15 + brownL * 0.25 + bubble * (1.0 - dropPan)) * 0.66
                                right = (lpR * streamR * 1.15 + brownR * 0.25 + bubble * dropPan) * 0.66
                            }

                            AmbientSound.MYNOISE -> {
                                // Layered warm Tibetan singing-bowl harmonic drone
                                val swellA = 0.65 + 0.35 * sin(2.0 * PI * 0.07 * t)
                                val swellB = 0.65 + 0.35 * sin(2.0 * PI * 0.05 * t + 1.2)
                                phaseA += 2.0 * PI * 136.1 / SAMPLE_RATE // Om fundamental
                                phaseB += 2.0 * PI * 272.2 / SAMPLE_RATE
                                phaseC += 2.0 * PI * 408.3 / SAMPLE_RATE
                                phaseD += 2.0 * PI * 204.15 / SAMPLE_RATE
                                lpL += 0.03 * (pinkL - lpL)
                                lpR += 0.03 * (pinkR - lpR)
                                left = (sin(phaseA) * 0.22 * swellA + sin(phaseB) * 0.09 * swellB + sin(phaseD) * 0.08 + sin(phaseC) * 0.03) + lpL * 0.16
                                right = (sin(phaseA + 0.08) * 0.22 * swellB + sin(phaseB) * 0.09 * swellA + sin(phaseD) * 0.08 + sin(phaseC) * 0.03) + lpR * 0.16
                            }

                            AmbientSound.A_SOFT_MURMUR -> {
                                // Cozy mix of fireplace crackle + distant thunder + gentle breeze
                                lpL += 0.04 * (brownL - lpL)
                                lpR += 0.04 * (brownR - lpR)
                                if (rand.nextInt(SAMPLE_RATE * 15) == 0 && thunderEnv < 0.04) {
                                    thunderEnv = 0.85
                                }
                                thunderEnv *= 0.99993
                                thunderPhase += 2.0 * PI * (46.0 + 9.0 * sin(t * 0.3)) / SAMPLE_RATE
                                subLp += 0.008 * (brownL - subLp)
                                val thunder = (sin(thunderPhase) * 0.28 + subLp * 2.1) * thunderEnv * 0.45
                                if (rand.nextInt(1500) == 0) {
                                    crackleEnv = rand.nextDouble(0.32, 0.88)
                                    cracklePan = rand.nextDouble(0.2, 0.8)
                                }
                                crackleEnv *= 0.965
                                val spark = wL * crackleEnv * 0.30
                                val flicker = 0.86 + 0.14 * sin(t * 1.7) * sin(t * 0.48)
                                left = (lpL * 1.75 * flicker + pinkL * 0.16 + thunder + spark * (1.0 - cracklePan)) * 0.70
                                right = (lpR * 1.75 * flicker + pinkR * 0.16 + thunder * 0.95 + spark * cracklePan) * 0.70
                            }

                            AmbientSound.LOFI_GIRL -> {
                                // Warm Rhodes chords + soft sub-bass + mellow kick + rain & vinyl crackle
                                val chordIdx = ((sampleIndex / lofiChordLen) % lofiChords.size).toInt()
                                val chordPos = (sampleIndex % lofiChordLen).toDouble() / lofiChordLen
                                val chordEnv = (1.0 - exp(-chordPos * 28.0)) * exp(-chordPos * 1.4)
                                val notes = lofiChords[chordIdx]
                                phaseA += 2.0 * PI * notes[0] / SAMPLE_RATE
                                phaseB += 2.0 * PI * notes[1] / SAMPLE_RATE
                                phaseC += 2.0 * PI * notes[2] / SAMPLE_RATE
                                phaseD += 2.0 * PI * notes[3] / SAMPLE_RATE
                                val trem = 0.82 + 0.18 * sin(2.0 * PI * 3.0 * t)
                                val keys = (sin(phaseA) * 0.34 + sin(phaseB) * 0.24 + sin(phaseC) * 0.21 + sin(phaseD) * 0.18) * chordEnv * trem * 0.24
                                val sub = sin(2.0 * PI * (notes[0] * 0.5) * t) * (0.55 + 0.45 * chordEnv) * 0.12
                                val beatPos = (sampleIndex % beatLenLofi).toDouble() / SAMPLE_RATE
                                val kick = sin(2.0 * PI * (46.0 + 68.0 * exp(-beatPos * 22.0)) * beatPos) * exp(-beatPos * 10.5) * 0.15
                                val hatPos = (sampleIndex % (beatLenLofi / 2L)).toDouble() / SAMPLE_RATE
                                val hat = (wL - wR) * exp(-hatPos * 60.0) * 0.018
                                val pop = if (rand.nextInt(5200) == 0) rand.nextDouble(-0.22, 0.22) else 0.0
                                lpL += 0.11 * (pinkL * 0.28 + pop - lpL)
                                lpR += 0.11 * (pinkR * 0.28 - pop * 0.7 - lpR)
                                left = (keys * 1.05 + sub + kick + hat * 0.6 + lpL * 0.55) * 0.84
                                right = (keys * 0.96 + sub + kick + hat * 0.95 + lpR * 0.55) * 0.84
                            }

                            AmbientSound.CHILLHOP -> {
                                // Bouncy jazzy Fmaj7–Em7–Dm7–Cmaj7 chords + crisp hi-hat brush + warm kick
                                val chordIdx = ((sampleIndex / chillChordLen) % chillhopChords.size).toInt()
                                val chordPos = (sampleIndex % chillChordLen).toDouble() / chillChordLen
                                val env = (1.0 - exp(-chordPos * 34.0)) * exp(-chordPos * 1.6)
                                val notes = chillhopChords[chordIdx]
                                phaseA += 2.0 * PI * notes[0] / SAMPLE_RATE
                                phaseB += 2.0 * PI * notes[1] / SAMPLE_RATE
                                phaseC += 2.0 * PI * notes[2] / SAMPLE_RATE
                                phaseD += 2.0 * PI * notes[3] / SAMPLE_RATE
                                val vibrato = 0.88 + 0.12 * sin(2.0 * PI * 4.2 * t)
                                val epiano = (sin(phaseA) * 0.30 + sin(phaseB) * 0.26 + sin(phaseC) * 0.22 + sin(phaseD) * 0.20) * env * vibrato * 0.25
                                val beatPos = (sampleIndex % beatLenChill).toDouble() / SAMPLE_RATE
                                val kick = sin(2.0 * PI * (52.0 + 78.0 * exp(-beatPos * 26.0)) * beatPos) * exp(-beatPos * 11.5) * 0.18
                                val hatPos = (sampleIndex % (beatLenChill / 2L)).toDouble() / SAMPLE_RATE
                                val hat = (wL - wR) * exp(-hatPos * 55.0) * 0.032
                                val dust = if (rand.nextInt(6000) == 0) rand.nextDouble(-0.18, 0.18) else 0.0
                                lpL += 0.12 * (pinkL * 0.22 + dust - lpL)
                                lpR += 0.12 * (pinkR * 0.22 - dust * 0.6 - lpR)
                                left = (epiano * 1.04 + kick + hat * 0.6 + lpL * 0.45) * 0.82
                                right = (epiano * 0.96 + kick + hat * 1.0 + lpR * 0.45) * 0.82
                            }

                            AmbientSound.OFF -> Unit
                        }

                        val outL = (left * smoothVol).coerceIn(-0.98, 0.98)
                        val outR = (right * smoothVol).coerceIn(-0.98, 0.98)
                        buffer[i] = (outL * Short.MAX_VALUE).toInt().toShort()
                        buffer[i + 1] = (outR * Short.MAX_VALUE).toInt().toShort()
                        i += 2
                        sampleIndex++
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } finally {
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        currentSound = AmbientSound.OFF
    }
}
