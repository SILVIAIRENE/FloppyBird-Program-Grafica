package com.graphics;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineEvent;

/**
 * Genera y reproduce efectos de sonido de forma programática usando
 * javax.sound.sampled (sin archivos de audio externos).
 *
 * Cada método construye un buffer PCM de 16 bits, lo carga en un Clip
 * y lo reproduce en un hilo separado para no bloquear el game loop.
 * El Clip se cierra automáticamente cuando termina de reproducirse.
 */
public class SoundManager {

    private static final int SAMPLE_RATE = 22050;

    // ── API pública ──────────────────────────────────────────────────────────

    /** Pip corto y agudo al saltar. */
    public static void playJump() {
        playEnvelope(900f, 0.07f, 0.25f);
    }

    /** Acorde ascendente breve al superar una tubería. */
    public static void playScore() {
        playEnvelope(1100f, 0.10f, 0.18f);
    }

    /** Tono descendente dramático al terminar la partida. */
    public static void playGameOver() {
        playDescend(760f, 110f, 0.32f, 0.72f);
    }

    /** Arpegio ascendente al subir de nivel. */
    public static void playLevelUp() {
        new Thread(() -> {
            int[] notas = {523, 659, 784, 1047}; // Do5, Mi5, Sol5, Do6
            for (int freq : notas) {
                playEnvelope(freq, 0.18f, 0.085f);
                try { Thread.sleep(65); } catch (Exception ignored) {}
            }
        }).start();
    }

    // ── Implementación ───────────────────────────────────────────────────────

    /**
     * Genera y reproduce un tono sinusoidal a frecuencia constante con
     * envolvente de ataque/caída para evitar clics al inicio y final.
     *
     * @param freq      frecuencia en Hz
     * @param amplitude amplitud (0..1)
     * @param seconds   duración en segundos
     */
    private static void playEnvelope(float freq, float amplitude, float seconds) {
        int n = (int) (SAMPLE_RATE * seconds);
        byte[] data = new byte[n * 2]; // 16 bits little-endian

        for (int i = 0; i < n; i++) {
            // Envolvente: rampa de 200 muestras al inicio y al final para evitar pop.
            double env = Math.min(1.0, Math.min(i / 200.0, (n - i) / 200.0));
            double sample = amplitude * env * Short.MAX_VALUE
                    * Math.sin(2.0 * Math.PI * freq * i / SAMPLE_RATE);
            short s = (short) sample;
            // Big-endian (requerido por AudioFormat con bigEndian=true)
            data[i * 2]     = (byte) (s >> 8);
            data[i * 2 + 1] = (byte) (s & 0xFF);
        }
        play(data, seconds);
    }

    /**
     * Genera un barrido descendente de frecuencia (para game over).
     *
     * @param freqStart frecuencia inicial (Hz)
     * @param freqEnd   frecuencia final (Hz)
     * @param amplitude amplitud (0..1)
     * @param seconds   duración
     */
    private static void playDescend(float freqStart, float freqEnd,
                                    float amplitude, float seconds) {
        int n = (int) (SAMPLE_RATE * seconds);
        byte[] data = new byte[n * 2];
        double phase = 0.0;

        for (int i = 0; i < n; i++) {
            float t    = (float) i / n;
            float freq = freqStart + t * (freqEnd - freqStart);
            double env = Math.min(1.0, (n - i) / 400.0);
            double sample = amplitude * env * Short.MAX_VALUE * Math.sin(phase);
            short s = (short) sample;
            data[i * 2]     = (byte) (s >> 8);
            data[i * 2 + 1] = (byte) (s & 0xFF);
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
        }
        play(data, seconds);
    }

    /** Carga el buffer en un Clip y lo reproduce de forma no bloqueante. */
    private static void play(byte[] pcm, float seconds) {
        try {
            AudioFormat fmt  = new AudioFormat(SAMPLE_RATE, 16, 1, true, true);
            DataLine.Info info = new DataLine.Info(Clip.class, fmt);
            Clip clip = (Clip) AudioSystem.getLine(info);
            clip.open(fmt, pcm, 0, pcm.length);

            // Liberar recursos en cuanto termine la reproducción.
            clip.addLineListener(e -> {
                if (e.getType() == LineEvent.Type.STOP) clip.close();
            });

            clip.start();
        } catch (Exception ignored) {
            // En entornos sin dispositivo de audio se ignora el error.
        }
    }
}
