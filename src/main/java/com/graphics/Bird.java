package com.graphics;

/**
 * Estado de un pájaro jugador.
 *
 * Cada jugador tiene:
 *  - posición horizontal fija (startX) y posición vertical dinámica (y).
 *  - velocidad vertical (velY) afectada por gravedad e impulso de salto.
 *  - color RGB para distinguirlos visualmente.
 *  - tecla GLFW de salto propia (jumpKey).
 *  - fase de animación del ala (wingPhase) y temporizador de parpadeo (blinkTimer).
 */
public class Bird {

    // Tamaño del cuerpo del pájaro en NDC.
    public static final float ANCHO = 0.10f;
    public static final float ALTO  = 0.10f;

    /** Posición horizontal fija en pantalla. */
    public final float startX;

    /** Posición vertical actual (centro del pájaro). */
    public float y;

    /** Velocidad vertical (positivo = sube). */
    public float velY;

    /** El pájaro sigue vivo (no chocó). */
    public boolean vivo;

    /** Puntos acumulados por este jugador. */
    public int puntaje;

    /** Fase de oscilación del ala para animación de aleteo. */
    public float wingPhase;

    /**
     * Temporizador que avanza tras la muerte para el efecto de parpadeo.
     * Cuando vivo=false, se incrementa en el loop de actualización.
     */
    public float blinkTimer;

    /** Color RGB del pájaro [0..1]. */
    public final float[] color;

    /** Número de jugador (1 ó 2) para la etiqueta HUD. */
    public final int playerNum;

    /** Código de tecla GLFW asociado al salto de este jugador. */
    public final int jumpKey;

    public Bird(float startX, int playerNum, float[] color, int jumpKey) {
        this.startX    = startX;
        this.playerNum = playerNum;
        this.color     = color;
        this.jumpKey   = jumpKey;
        reset();
    }

    /** Reinicia el estado para una nueva partida sin cambiar la config fija. */
    public void reset() {
        y          = 0.0f;
        velY       = 0.0f;
        vivo       = true;
        puntaje    = 0;
        wingPhase  = 0.0f;
        blinkTimer = 0.0f;
    }

    // ── Bordes AABB ──────────────────────────────────────────────────────────

    public float left()   { return startX - ANCHO * 0.5f; }
    public float right()  { return startX + ANCHO * 0.5f; }
    public float top()    { return y + ALTO * 0.5f; }
    public float bottom() { return y - ALTO * 0.5f; }
}
