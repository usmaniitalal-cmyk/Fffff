package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural audio engine providing continuous RPM-mapped engine hum,
 * drift tire scrub, and crisp one-shot automotive chimes without external audio files.
 */
class SoundEngine {
  private val sampleRate = 22050
  @Volatile var enabled: Boolean = true
  @Volatile var isDriving: Boolean = false
  @Volatile var rpmFraction: Float = 0.1f
  @Volatile var throttle: Float = 0f
  @Volatile var isDrifting: Boolean = false
  @Volatile var rainIntensity: Float = 0f

  @Volatile private var running = false
  private var worker: Thread? = null
  private var track: AudioTrack? = null

  @Volatile private var oneShotType: Int = 0 // 1=latch, 2=sale, 3=detail, 4=horn, 5=bump, 6=thunder
  @Volatile private var oneShotPhase: Float = 0f
  @Volatile private var oneShotTime: Float = 0f
  @Volatile private var oneShotActive: Boolean = false

  fun start() {
    if (running) return
    running = true
    worker = thread(isDaemon = true, name = "SolsticeAudio") {
      var localTrack: AudioTrack? = null
      try {
        val rawMinBuf = AudioTrack.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        )
        if (rawMinBuf <= 0) {
          com.example.diagnostics.AppErrorReporter.record(
            com.example.diagnostics.DiagnosticSeverity.WARNING,
            "Audio",
            "Audio hardware unavailable (minBuf=$rawMinBuf) — running muted",
          )
          running = false
          return@thread
        }
        val minBuf = rawMinBuf.coerceAtLeast(1024)
        val audio = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(minBuf * 2)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
        if (audio.state != AudioTrack.STATE_INITIALIZED) {
          runCatching { audio.release() }
          com.example.diagnostics.AppErrorReporter.record(
            com.example.diagnostics.DiagnosticSeverity.WARNING,
            "Audio",
            "AudioTrack failed to initialize (state=${audio.state}) — running muted",
          )
          running = false
          return@thread
        }
        localTrack = audio
        track = audio
        audio.play()

        val buffer = ShortArray(512)
        var enginePhase = 0.0
        var subPhase = 0.0
        var rainFilter = 0.0
        var thunderFilter = 0.0
        val rng = Random(7)

        var consecutiveWriteErrors = 0
        while (running) {
          if (!enabled) {
            buffer.fill(0)
            val written = runCatching { audio.write(buffer, 0, buffer.size) }.getOrDefault(-1)
            if (written == AudioTrack.ERROR_DEAD_OBJECT) break
            Thread.sleep(24)
            continue
          }

          val driveGain = if (isDriving) 1.0f else 0.0f
          val baseFreq = 52.0 + rpmFraction * 138.0
          val rain = rainIntensity.coerceIn(0f, 1f)
          val dt = 1.0 / sampleRate

          for (i in buffer.indices) {
            var sample = 0.0
            if (driveGain > 0.01f) {
              enginePhase += baseFreq * 2.0 * PI * dt
              subPhase += baseFreq * 0.5 * 2.0 * PI * dt
              val harmonic = sin(enginePhase) * 0.45 +
                sin(enginePhase * 2.0) * (0.20 + throttle * 0.16) +
                sin(subPhase) * 0.35
              val gain = (0.045 + throttle * 0.075 + rpmFraction * 0.045) * driveGain
              sample += harmonic * gain
              if (isDrifting) {
                sample += (rng.nextDouble() * 2.0 - 1.0) * 0.055
              }
            }

            // Soft low-passed coastal rainfall bed
            if (rain > 0.02f) {
              val white = rng.nextDouble() * 2.0 - 1.0
              rainFilter += (white - rainFilter) * 0.18
              sample += rainFilter * (rain * 0.065)
            }

            if (oneShotActive) {
              val t = oneShotTime
              oneShotTime += dt.toFloat()
              when (oneShotType) {
                1 -> { // Door latch thud
                  val env = exp(-t * 28.0)
                  sample += sin(t * 115.0 * 2.0 * PI) * env * 0.35
                  if (t > 0.16f) oneShotActive = false
                }
                2 -> { // Sale celebration chord
                  val env = exp(-t * 3.8)
                  sample += (sin(t * 523.25 * 2.0 * PI) +
                    sin(t * 659.25 * 2.0 * PI) +
                    sin(t * 783.99 * 2.0 * PI)) * env * 0.12
                  if (t > 0.9f) oneShotActive = false
                }
                3 -> { // Detail shimmer
                  val env = exp(-t * 6.0)
                  sample += (sin(t * 880.0 * 2.0 * PI) + sin(t * 1318.5 * 2.0 * PI)) * env * 0.10
                  if (t > 0.45f) oneShotActive = false
                }
                4 -> { // Luxury dual-tone horn
                  val env = if (t < 0.28f) 1.0 else exp(-(t - 0.28) * 18.0)
                  sample += (sin(t * 415.0 * 2.0 * PI) + sin(t * 523.0 * 2.0 * PI)) * env * 0.14
                  if (t > 0.45f) oneShotActive = false
                }
                5 -> { // Collision thump
                  val env = exp(-t * 16.0)
                  sample += (sin(t * 72.0 * 2.0 * PI) + (rng.nextDouble() - 0.5) * 0.6) * env * 0.32
                  if (t > 0.22f) oneShotActive = false
                }
                6 -> { // Rolling distant thunder
                  val env = if (t < 0.15f) (t / 0.15f).toDouble() else exp(-(t - 0.15) * 1.45)
                  val noise = rng.nextDouble() * 2.0 - 1.0
                  thunderFilter += (noise - thunderFilter) * 0.045
                  sample += (thunderFilter * 0.65 + sin(t * 48.0 * 2.0 * PI) * 0.20) * env * 0.48
                  if (t > 2.6f) oneShotActive = false
                }
              }
            }

            buffer[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
          }
          if (running) {
            val written = runCatching { audio.write(buffer, 0, buffer.size) }.getOrDefault(-1)
            if (written == AudioTrack.ERROR_DEAD_OBJECT) {
              com.example.diagnostics.AppErrorReporter.record(
                com.example.diagnostics.DiagnosticSeverity.WARNING,
                "Audio",
                "AudioTrack object lost — stopping audio loop",
              )
              break
            }
            if (written <= 0) {
              consecutiveWriteErrors++
              if (consecutiveWriteErrors >= 10) {
                com.example.diagnostics.AppErrorReporter.record(
                  com.example.diagnostics.DiagnosticSeverity.WARNING,
                  "Audio",
                  "Audio write failed repeatedly (code=$written) — muting",
                )
                break
              }
              Thread.sleep(40)
            } else {
              consecutiveWriteErrors = 0
            }
          }
        }
      } catch (t: Throwable) {
        com.example.diagnostics.AppErrorReporter.record(
          com.example.diagnostics.DiagnosticSeverity.WARNING,
          "Audio",
          "Procedural audio stopped cleanly after error",
          t,
        )
      } finally {
        runCatching { localTrack?.stop() }
        runCatching { localTrack?.release() }
        if (track === localTrack) track = null
        running = false
      }
    }
  }

  fun playDoorLatch() = trigger(1)
  fun playSaleChime() = trigger(2)
  fun playDetailShimmer() = trigger(3)
  fun playHorn() = trigger(4)
  fun playImpact() = trigger(5)
  fun playThunder() = trigger(6)

  private fun trigger(type: Int) {
    if (!enabled) return
    oneShotType = type
    oneShotPhase = 0f
    oneShotTime = 0f
    oneShotActive = true
  }

  fun stop() {
    running = false
    runCatching { worker?.join(200) }
    runCatching {
      track?.stop()
      track?.release()
    }
    track = null
    worker = null
  }
}
