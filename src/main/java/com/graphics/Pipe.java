package com.graphics;

/**
 * Modelo de datos de una tubería (obstáculo).
 *
 * gapAlto se guarda por instancia para que el cambio de dificultad
 * no afecte retroactivamente a las tuberías ya visibles en pantalla.
 */
public class Pipe {

    /** Posición horizontal del centro de la tubería (NDC). */
    public float x;

    /** Centro vertical del hueco entre tramos superior e inferior. */
    public float gapCentroY;

    /** Alto del hueco; disminuye con el nivel de dificultad. */
    public float gapAlto;

    /** Evita contar el punto dos veces para la misma tubería. */
    public boolean puntuada;

    public Pipe(float x, float gapCentroY, float gapAlto) {
        this.x          = x;
        this.gapCentroY = gapCentroY;
        this.gapAlto    = gapAlto;
    }
}
