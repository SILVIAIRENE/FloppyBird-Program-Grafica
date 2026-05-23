package com.graphics;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;

/**
 * AppFlappyBird — Flappy Bird 2 jugadores con OpenGL 3.3 core profile.
 *
 * Requerimientos implementados:
 *  2.1  Pájaro compuesto: cuerpo, pico (triángulo), ala animada, cola, ojo + pupila.
 *       Toda la composición rota con la velocidad vertical del pájaro.
 *  2.2  Dos jugadores simultáneos: J1 = SPACE, J2 = W / ↑.
 *       Puntajes independientes, tuberías compartidas. La partida termina
 *       solo cuando ambos pájaros han muerto.
 *  2.3  Dificultad progresiva: cada PUNTOS_POR_NIVEL puntos sube un nivel.
 *       Aumenta velocidad de tuberías, reduce tiempo de spawn y reduce el gap.
 *       Se refleja en la barra de título y en el HUD de nivel.
 *  2.4  Interfaz mejorada: cielo con gradiente, nubes con parallax, suelo,
 *       caps en tuberías, pantalla de inicio, pantalla de game over,
 *       HUD con dígitos 7 segmentos para puntajes y nivel,
 *       efecto de parpadeo al morir, y efectos de sonido programáticos.
 *
 * Arquitectura de clases:
 *   AppFlappyBird  → bucle principal + lógica de juego + renderizado orquestado
 *   Renderer       → pipeline OpenGL: quad / triángulo / círculo / dígitos
 *   Bird           → estado de cada jugador (posición, velocidad, color, tecla)
 *   Pipe           → datos de cada obstáculo (x, gapCentroY, gapAlto)
 *   SoundManager   → efectos de sonido PCM generados programáticamente
 */
public class AppFlappyBird {

    // ── Modo de juego ────────────────────────────────────────────────────────

    /**
     * Pon en TRUE para probar con un solo pájaro (J1 únicamente).
     * El J2 aparece deshabilitado desde el inicio.
     * Cambia a FALSE para volver al modo de 2 jugadores del parcial.
     */
    private static final boolean UN_JUGADOR = true;

    // ── Ventana ──────────────────────────────────────────────────────────────

    private static final int ANCHO = 900;
    private static final int ALTO  = 700;

    // ── Física ───────────────────────────────────────────────────────────────

    private static final float GRAVEDAD          = -1.9f;
    private static final float IMPULSO_SALTO     =  0.85f;
    private static final float VELOCIDAD_MAX_CAIDA = -1.8f;

    // Límite inferior del juego: coincide con la franja de suelo visible.
    private static final float SUELO_Y = -0.84f;

    // ── Tuberías ─────────────────────────────────────────────────────────────

    private static final float TUBERIA_ANCHO   = 0.18f;
    private static final float GAP_ALTO_BASE   = 0.48f;
    private static final float VELOCIDAD_BASE  = 0.62f;
    private static final float SPAWN_BASE      = 1.5f;
    private static final float GAP_MIN_CENTRO  = -0.45f;
    private static final float GAP_MAX_CENTRO  =  0.45f;

    // ── Dificultad progresiva (req 2.3) ──────────────────────────────────────

    private static final int   PUNTOS_POR_NIVEL  = 5;
    private static final float VELOCIDAD_MAX_LIM = 1.40f;  // techo de velocidad
    private static final float GAP_ALTO_MIN      = 0.30f;  // gap mínimo jugable
    private static final float SPAWN_MIN         = 0.85f;  // spawn mínimo

    // ── Estado OpenGL / ventana ───────────────────────────────────────────────

    private long     window;
    private Renderer renderer;

    // ── Estado del juego ─────────────────────────────────────────────────────

    private enum Estado { INICIO, JUGANDO, GAME_OVER }
    private Estado estado;

    private Bird bird1;  // Jugador 1: amarillo, tecla SPACE
    private Bird bird2;  // Jugador 2: cian,     tecla W / ↑

    private final List<Pipe> tuberias = new ArrayList<>();
    private float timerSpawn;

    // Valores de dificultad actuales (varían por nivel)
    private float velocidadActual;
    private float tiempoSpawn;
    private float gapAltoActual;
    private int   nivel;

    // ── Input (detección de flanco) ───────────────────────────────────────────

    private boolean prevSpace, prevW, prevR;

    // ── Nubes (parallax) ──────────────────────────────────────────────────────

    private static final int NUM_NUBES = 6;
    private final float[] nubeX = new float[NUM_NUBES];
    private final float[] nubeY = new float[NUM_NUBES];
    private float nubeOffset;

    private final Random rng = new Random();

    // ── Estado UI mejorado ────────────────────────────────────────────────────

    /** Puntuación máxima de la sesión (récord). */
    private int   recordPuntaje   = 0;
    /** Tiempo restante del efecto de destello en el HUD al puntuar (seg). */
    private float scoreFlashTimer = 0f;
    /** Desplazamiento acumulado del suelo animado. */
    private float groundOffset    = 0f;
    /** Temporizador general de animación (pulsos, efectos de pantalla). */
    private float animTimer       = 0f;

    // ════════════════════════════════════════════════════════════════════════
    // Flujo principal
    // ════════════════════════════════════════════════════════════════════════

    public void run() {
        init();
        resetGame();
        loop();
        cleanup();
    }

    // ── Inicialización ───────────────────────────────────────────────────────

    private void init() {
        if (!GLFW.glfwInit()) {
            throw new IllegalStateException("No se pudo iniciar GLFW");
        }

        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE,           GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE,         GLFW.GLFW_TRUE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE,    GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);

        window = GLFW.glfwCreateWindow(ANCHO, ALTO, "Flappy Bird — 2 Jugadores", 0, 0);
        if (window == 0) throw new RuntimeException("No se pudo crear la ventana");

        GLFW.glfwMakeContextCurrent(window);
        GLFW.glfwSwapInterval(1);
        GLFW.glfwShowWindow(window);
        GL.createCapabilities();

        renderer = new Renderer();
        renderer.init();

        // Generar posiciones iniciales de nubes bien distribuidas.
        for (int i = 0; i < NUM_NUBES; i++) {
            nubeX[i] = -1.0f + i * (2.0f / NUM_NUBES);
            nubeY[i] = 0.35f + rng.nextFloat() * 0.55f;
        }
    }

    // ── Reset de partida ─────────────────────────────────────────────────────

    private void resetGame() {
        // J1: amarillo dorado — tecla SPACE
        bird1 = new Bird(-0.45f, 1,
                new float[]{0.98f, 0.82f, 0.10f},
                GLFW.GLFW_KEY_SPACE);
        // J2: cian — tecla W o ↑ (deshabilitado en modo UN_JUGADOR)
        bird2 = new Bird(-0.30f, 2,
                new float[]{0.15f, 0.88f, 0.98f},
                GLFW.GLFW_KEY_W);
        if (UN_JUGADOR) bird2.vivo = false;  // J2 inactivo en modo 1P

        tuberias.clear();
        timerSpawn       = 0f;
        velocidadActual  = VELOCIDAD_BASE;
        tiempoSpawn      = SPAWN_BASE;
        gapAltoActual    = GAP_ALTO_BASE;
        nivel            = 1;
        nubeOffset       = 0f;
        estado           = Estado.INICIO;
        actualizarTitulo();
    }

    // ════════════════════════════════════════════════════════════════════════
    // Bucle principal
    // ════════════════════════════════════════════════════════════════════════

    private void loop() {
        float ultimoTiempo = (float) GLFW.glfwGetTime();
        while (!GLFW.glfwWindowShouldClose(window)) {
            float ahora = (float) GLFW.glfwGetTime();
            float dt = Math.min(ahora - ultimoTiempo, 0.033f);
            ultimoTiempo = ahora;

            procesarInput();
            actualizar(dt);
            render();

            GLFW.glfwSwapBuffers(window);
            GLFW.glfwPollEvents();
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Input
    // ════════════════════════════════════════════════════════════════════════

    private void procesarInput() {
        if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_ESCAPE) == GLFW.GLFW_PRESS) {
            GLFW.glfwSetWindowShouldClose(window, true);
        }

        boolean spaceAhora = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
        boolean wAhora     = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_W)     == GLFW.GLFW_PRESS
                          || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_UP)    == GLFW.GLFW_PRESS;
        boolean rAhora     = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_R)     == GLFW.GLFW_PRESS;

        switch (estado) {
            case INICIO -> {
                // Cualquier tecla de salto inicia la partida para su jugador.
                if (spaceAhora && !prevSpace) {
                    estado = Estado.JUGANDO;
                    bird1.velY = IMPULSO_SALTO;
                    SoundManager.playJump();
                }
                if (wAhora && !prevW) {
                    estado = Estado.JUGANDO;
                    bird2.velY = IMPULSO_SALTO;
                    SoundManager.playJump();
                }
            }
            case JUGANDO -> {
                if (spaceAhora && !prevSpace && bird1.vivo) {
                    bird1.velY = IMPULSO_SALTO;
                    SoundManager.playJump();
                }
                if (!UN_JUGADOR && wAhora && !prevW && bird2.vivo) {
                    bird2.velY = IMPULSO_SALTO;
                    SoundManager.playJump();
                }
            }
            case GAME_OVER -> {
                if ((spaceAhora && !prevSpace) || (rAhora && !prevR)) {
                    resetGame();
                    estado = Estado.JUGANDO;
                    bird1.velY = IMPULSO_SALTO;
                    bird2.velY = IMPULSO_SALTO;
                }
            }
        }

        prevSpace = spaceAhora;
        prevW     = wAhora;
        prevR     = rAhora;
    }

    // ════════════════════════════════════════════════════════════════════════
    // Actualización de lógica
    // ════════════════════════════════════════════════════════════════════════

    private void actualizar(float dt) {
        // Timers que corren independientemente del estado (intro, jugando, game over)
        animTimer += dt;
        if (scoreFlashTimer > 0f) scoreFlashTimer = Math.max(0f, scoreFlashTimer - dt);

        if (estado != Estado.JUGANDO) return;

        // Suelo animado: avanza con la velocidad de las tuberías
        groundOffset += velocidadActual * dt;
        if (groundOffset > 2.0f) groundOffset -= 2.0f;

        // Animación de ala (frecuencia un poco mayor cuando va rápido)
        float wingFreq = 12.0f + Math.abs(bird1.velY) * 2f;
        bird1.wingPhase += dt * wingFreq;
        bird2.wingPhase += dt * (12.0f + Math.abs(bird2.velY) * 2f);

        // Parallax de nubes (25 % de la velocidad de tuberías)
        nubeOffset += velocidadActual * 0.25f * dt;
        if (nubeOffset > 2.0f) nubeOffset -= 2.0f;

        // Física de cada pájaro
        actualizarPajaro(bird1, dt);
        actualizarPajaro(bird2, dt);

        // Spawn y movimiento de tuberías
        timerSpawn += dt;
        if (timerSpawn >= tiempoSpawn) {
            timerSpawn = 0f;
            spawnTuberia();
        }

        Iterator<Pipe> it = tuberias.iterator();
        while (it.hasNext()) {
            Pipe p = it.next();
            p.x -= velocidadActual * dt;

            // Puntuar cuando la tubería pasa la posición de referencia (J1).
            if (!p.puntuada && (p.x + TUBERIA_ANCHO * 0.5f) < bird1.startX) {
                p.puntuada = true;
                boolean punto = false;
                if (bird1.vivo) { bird1.puntaje++; punto = true; }
                if (bird2.vivo) { bird2.puntaje++; punto = true; }
                if (punto) {
                    SoundManager.playScore();
                    ajustarDificultad();
                    actualizarTitulo();
                    scoreFlashTimer = 0.35f;
                    int mejor = Math.max(bird1.puntaje, bird2.puntaje);
                    if (mejor > recordPuntaje) recordPuntaje = mejor;
                }
            }

            // Colisión AABB con cada pájaro vivo
            if (bird1.vivo && colisiona(bird1, p)) { matarPajaro(bird1); }
            if (bird2.vivo && colisiona(bird2, p)) { matarPajaro(bird2); }

            // Remover tuberías fuera de pantalla
            if (p.x + TUBERIA_ANCHO * 0.5f < -1.3f) it.remove();
        }

        // Fin de partida:
        // - modo 1P: solo cuando J1 muere
        // - modo 2P: cuando ambos han muerto
        boolean finPartida = UN_JUGADOR
                ? !bird1.vivo
                : !bird1.vivo && !bird2.vivo;

        if (finPartida && estado == Estado.JUGANDO) {
            estado = Estado.GAME_OVER;
            SoundManager.playGameOver();
            actualizarTitulo();
        }
    }

    /** Física vertical de un pájaro + colisión con suelo/techo. */
    private void actualizarPajaro(Bird b, float dt) {
        if (!b.vivo) {
            // El pájaro muerto sigue animando el blinkTimer para el efecto de parpadeo.
            b.blinkTimer += dt;
            return;
        }
        b.velY += GRAVEDAD * dt;
        if (b.velY < VELOCIDAD_MAX_CAIDA) b.velY = VELOCIDAD_MAX_CAIDA;
        b.y += b.velY * dt;

        if (b.top() >= 0.97f || b.bottom() <= SUELO_Y) {
            matarPajaro(b);
        }
    }

    private void matarPajaro(Bird b) {
        b.vivo = false;
        actualizarTitulo();
    }

    private void spawnTuberia() {
        float centro = GAP_MIN_CENTRO + rng.nextFloat() * (GAP_MAX_CENTRO - GAP_MIN_CENTRO);
        tuberias.add(new Pipe(1.2f, centro, gapAltoActual));
    }

    // ── Colisión AABB ────────────────────────────────────────────────────────

    private boolean colisiona(Bird b, Pipe p) {
        boolean overlapX = b.right() > p.x - TUBERIA_ANCHO * 0.5f
                        && b.left()  < p.x + TUBERIA_ANCHO * 0.5f;
        if (!overlapX) return false;

        float gapTop    = p.gapCentroY + p.gapAlto * 0.5f;
        float gapBottom = p.gapCentroY - p.gapAlto * 0.5f;
        return b.top() > gapTop || b.bottom() < gapBottom;
    }

    // ── Dificultad progresiva (req 2.3) ──────────────────────────────────────

    /**
     * Recalcula velocidad, frecuencia de spawn y tamaño del gap según el
     * mejor puntaje actual. Cada PUNTOS_POR_NIVEL puntos sube un nivel.
     * Los tres parámetros tienen un techo/suelo para que el juego siga siendo jugable.
     */
    private void ajustarDificultad() {
        int mejorPuntaje = Math.max(bird1.puntaje, bird2.puntaje);
        int nuevoNivel   = 1 + mejorPuntaje / PUNTOS_POR_NIVEL;

        if (nuevoNivel != nivel) {
            nivel = nuevoNivel;
            SoundManager.playLevelUp();
            velocidadActual = Math.min(VELOCIDAD_MAX_LIM,
                    VELOCIDAD_BASE + (nivel - 1) * 0.08f);
            tiempoSpawn = Math.max(SPAWN_MIN,
                    SPAWN_BASE  - (nivel - 1) * 0.06f);
            gapAltoActual = Math.max(GAP_ALTO_MIN,
                    GAP_ALTO_BASE - (nivel - 1) * 0.02f);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Renderizado
    // ════════════════════════════════════════════════════════════════════════

    private void render() {
        GL11.glClearColor(0.50f, 0.78f, 0.92f, 1.0f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

        renderer.beginFrame();

        dibujarFondo();
        dibujarTuberias();
        dibujarPajaro(bird1);
        if (!UN_JUGADOR) dibujarPajaro(bird2);
        dibujarHUD();

        if (estado == Estado.INICIO)     dibujarPantallaInicio();
        if (estado == Estado.GAME_OVER)  dibujarPantallaGameOver();
    }

    // ── Fondo: gradiente + nubes + suelo (req 2.4) ───────────────────────────

    private void dibujarFondo() {
        // Gradiente de cielo: franjas horizontales de azul claro a azul intenso.
        renderer.drawRect(0f,  0.78f, 2f, 0.44f, 0.45f, 0.72f, 0.95f);
        renderer.drawRect(0f,  0.42f, 2f, 0.28f, 0.52f, 0.80f, 0.93f);
        renderer.drawRect(0f,  0.10f, 2f, 0.36f, 0.57f, 0.83f, 0.91f);
        renderer.drawRect(0f, -0.28f, 2f, 0.52f, 0.62f, 0.86f, 0.90f);
        renderer.drawRect(0f, -0.70f, 2f, 0.52f, 0.64f, 0.87f, 0.88f);

        // Sol: halo exterior (amarillo pálido) + núcleo brillante.
        renderer.drawCircle(0.72f, 0.80f, 0.115f, 1.0f,  0.97f, 0.70f);
        renderer.drawCircle(0.72f, 0.80f, 0.078f, 1.0f,  0.93f, 0.28f);

        // Siluetas de montañas lejanas (detrás de las nubes, delante del cielo).
        float mc  = 0.35f;
        float mcg = mc * 1.10f;
        float mcb = mc * 1.30f;
        // Montaña izquierda
        renderer.drawRect(-0.45f, -0.730f, 0.55f, 0.135f, mc,          mcg,          mcb         );
        renderer.drawRect(-0.45f, -0.660f, 0.38f, 0.060f, mc,          mcg,          mcb         );
        renderer.drawRect(-0.45f, -0.632f, 0.22f, 0.040f, mc,          mcg,          mcb         );
        // Montaña derecha
        renderer.drawRect( 0.42f, -0.745f, 0.62f, 0.110f, mc * 0.88f, mcg * 0.88f, mcb * 0.88f);
        renderer.drawRect( 0.42f, -0.683f, 0.44f, 0.060f, mc * 0.88f, mcg * 0.88f, mcb * 0.88f);
        renderer.drawRect( 0.42f, -0.655f, 0.26f, 0.040f, mc * 0.88f, mcg * 0.88f, mcb * 0.88f);
        // Montaña central (más lejana = ligeramente más clara por perspectiva atmosférica)
        renderer.drawRect(-0.08f, -0.755f, 0.48f, 0.095f, mc * 0.78f, mcg * 0.80f, mcb * 0.83f);
        renderer.drawRect(-0.08f, -0.705f, 0.30f, 0.048f, mc * 0.78f, mcg * 0.80f, mcb * 0.83f);

        // Nubes con efecto parallax (ligeramente más esponjosas con un rect extra).
        for (int i = 0; i < NUM_NUBES; i++) {
            float cx = ((nubeX[i] - nubeOffset + 3f) % 2f) - 1f;
            float cy = nubeY[i];
            renderer.drawRect(cx,          cy,          0.30f, 0.10f, 0.97f, 0.97f, 0.97f);
            renderer.drawRect(cx + 0.07f,  cy + 0.06f, 0.22f, 0.10f, 1.0f,  1.0f,  1.0f);
            renderer.drawRect(cx - 0.07f,  cy + 0.05f, 0.18f, 0.08f, 0.95f, 0.95f, 0.95f);
            renderer.drawRect(cx,          cy + 0.09f, 0.12f, 0.06f, 0.99f, 0.99f, 1.0f);
        }

        // Suelo: franja verde + base café.
        renderer.drawRect(0f, -0.885f, 2f, 0.065f, 0.33f, 0.64f, 0.23f);
        renderer.drawRect(0f, -0.955f, 2f, 0.075f, 0.52f, 0.38f, 0.18f);

        // Rayas animadas del suelo: se desplazan a la misma velocidad que las tuberías.
        float stripeSpacing = 0.20f;
        int   numStripes    = (int)(2.0f / stripeSpacing) + 3;
        float phase         = groundOffset % stripeSpacing;
        for (int i = 0; i < numStripes; i++) {
            float tx = -1.0f + i * stripeSpacing - phase;
            renderer.drawRect(tx, -0.885f, 0.006f, 0.065f, 0.24f, 0.54f, 0.15f);
        }
    }

    // ── Tuberías con caps (req 2.4) ──────────────────────────────────────────

    private void dibujarTuberias() {
        for (Pipe p : tuberias) {
            float gapTop    = p.gapCentroY + p.gapAlto * 0.5f;
            float gapBottom = p.gapCentroY - p.gapAlto * 0.5f;

            // Tramo superior
            float altSup = 1.0f - gapTop;
            if (altSup > 0f) {
                float yCentSup = gapTop + altSup * 0.5f;
                renderer.drawRect(p.x, yCentSup, TUBERIA_ANCHO, altSup, 0.20f, 0.68f, 0.25f);
                // Cap (borde inferior del tramo superior, ligeramente más ancho y oscuro)
                renderer.drawRect(p.x, gapTop + 0.025f, TUBERIA_ANCHO + 0.025f, 0.05f,
                        0.15f, 0.55f, 0.20f);
            }

            // Tramo inferior
            float altInf = gapBottom + 1.0f;
            if (altInf > 0f) {
                float yCentInf = -1.0f + altInf * 0.5f;
                renderer.drawRect(p.x, yCentInf, TUBERIA_ANCHO, altInf, 0.20f, 0.68f, 0.25f);
                // Cap
                renderer.drawRect(p.x, gapBottom - 0.025f, TUBERIA_ANCHO + 0.025f, 0.05f,
                        0.15f, 0.55f, 0.20f);
            }
        }
    }

    // ── Pájaro compuesto (req 2.1) ───────────────────────────────────────────

    /**
     * Dibuja el pájaro como composición de varias primitivas:
     *   - Ala   (rect animado)
     *   - Cuerpo (rect, figura principal)
     *   - Cola   (triángulo apuntando atrás)
     *   - Pico   (triángulo apuntando adelante)
     *   - Ojo   (círculo blanco) + Pupila (círculo oscuro)
     *
     * Cada parte se rotaciona coherentemente alrededor del centro del pájaro
     * en función de su velocidad vertical (efecto de inclinación).
     * Cuando el pájaro está muerto parpadea usando blinkTimer.
     */
    private void dibujarPajaro(Bird b) {
        // Efecto de parpadeo al morir (req 2.4): alterna visible/invisible.
        if (!b.vivo && (int)(b.blinkTimer / 0.08f) % 2 == 1) return;

        float bx = b.startX;
        float by = b.y;
        float bw = Bird.ANCHO;
        float bh = Bird.ALTO;
        float[] c = b.color;

        // Ángulo de inclinación según velocidad vertical:
        //   velY positivo → nariz arriba (rot positivo = CCW)
        //   velY negativo → nariz abajo
        float rot;
        if (!b.vivo) {
            rot = -1.1f;  // caído boca abajo cuando muerto
        } else {
            rot = (float) Math.atan2(b.velY * 0.55, 1.0);
            rot = Math.max(-0.85f, Math.min(0.95f, rot));
        }

        float cosR = (float) Math.cos(rot);
        float sinR = (float) Math.sin(rot);

        // ── Ala (antes del cuerpo para quedar detrás) ────────────────────────
        float wingSwing  = (float) Math.sin(b.wingPhase) * 0.016f;
        float[] wingOff  = rotarOffset(-0.005f, -bh * 0.20f + wingSwing, cosR, sinR);
        renderer.drawRect(
                bx + wingOff[0], by + wingOff[1],
                bw * 0.65f, bh * 0.38f, rot,
                c[0] * 0.80f, c[1] * 0.80f, c[2] * 0.80f);

        // ── Cuerpo ───────────────────────────────────────────────────────────
        renderer.drawRect(bx, by, bw, bh, rot, c[0], c[1], c[2]);

        // ── Cola (triángulo apuntando a la izquierda del pájaro) ─────────────
        float[] colaOff = rotarOffset(-bw * 0.54f, 0.0f, cosR, sinR);
        renderer.drawTriangle(
                bx + colaOff[0], by + colaOff[1],
                0.055f, 0.042f, (float)(rot + Math.PI),
                c[0] * 0.75f, c[1] * 0.65f, c[2] * 0.25f);

        // ── Pico (triángulo apuntando a la derecha del pájaro) ───────────────
        float[] picoOff = rotarOffset(bw * 0.54f, 0.005f, cosR, sinR);
        renderer.drawTriangle(
                bx + picoOff[0], by + picoOff[1],
                0.042f, 0.028f, rot,
                1.0f, 0.52f, 0.08f);

        // ── Ojo blanco ───────────────────────────────────────────────────────
        float[] ojoOff = rotarOffset(bw * 0.22f, bh * 0.24f, cosR, sinR);
        renderer.drawCircle(
                bx + ojoOff[0], by + ojoOff[1],
                0.019f,
                1.0f, 1.0f, 1.0f);

        // ── Pupila ───────────────────────────────────────────────────────────
        float[] pupilaOff = rotarOffset(bw * 0.28f, bh * 0.24f, cosR, sinR);
        renderer.drawCircle(
                bx + pupilaOff[0], by + pupilaOff[1],
                0.009f,
                0.08f, 0.08f, 0.18f);
    }

    /**
     * Rota un offset local (lx, ly) por el ángulo de inclinación del pájaro.
     * Permite que todos los componentes del pájaro giren coherentemente
     * alrededor del centro del cuerpo.
     */
    private float[] rotarOffset(float lx, float ly, float cosR, float sinR) {
        return new float[]{
            lx * cosR - ly * sinR,
            lx * sinR + ly * cosR
        };
    }

    // ── HUD con dígitos 7 segmentos (req 2.4) ────────────────────────────────

    private void dibujarHUD() {
        // Color del puntaje: destello amarillo-blanco al puntuar, color normal en otro caso.
        boolean flashing = scoreFlashTimer > 0f;
        float[] fc1 = flashing ? new float[]{1.0f, 1.0f, 0.28f} : bird1.color;
        float[] fc2 = flashing ? new float[]{1.0f, 1.0f, 0.28f} : bird2.color;

        if (UN_JUGADOR) {
            // ── Modo 1P: puntaje centrado ───────────────────────────────────
            renderer.drawRect(0f, 0.905f, 0.40f, 0.115f, 0.05f, 0.05f, 0.07f);
            renderer.drawNumber(bird1.puntaje, -0.085f, 0.905f, 0.085f, 0.008f,
                    fc1[0], fc1[1], fc1[2]);

            // Récord de sesión en esquina superior izquierda
            if (recordPuntaje > 0) {
                renderer.drawRect(-0.70f, 0.905f, 0.28f, 0.072f, 0.04f, 0.04f, 0.06f);
                renderer.drawStringCentered("BEST", -0.775f, 0.905f, 0.035f, 0.003f,
                        0.58f, 0.58f, 0.68f);
                renderer.drawNumberCentered(recordPuntaje, -0.615f, 0.905f, 0.045f, 0.004f,
                        0.90f, 0.82f, 0.24f);
            }
        } else {
            // ── Modo 2P: J1 izquierda, J2 derecha ──────────────────────────
            renderer.drawRect(-0.72f, 0.905f, 0.40f, 0.115f, 0.05f, 0.05f, 0.07f);
            renderer.drawRect(-0.91f, 0.905f, 0.016f, 0.08f,
                    bird1.color[0], bird1.color[1], bird1.color[2]);
            renderer.drawNumber(bird1.puntaje, -0.89f, 0.905f, 0.085f, 0.008f,
                    fc1[0], fc1[1], fc1[2]);

            renderer.drawRect(0.72f, 0.905f, 0.40f, 0.115f, 0.05f, 0.05f, 0.07f);
            renderer.drawRect(0.91f, 0.905f, 0.016f, 0.08f,
                    bird2.color[0], bird2.color[1], bird2.color[2]);
            renderer.drawNumber(bird2.puntaje, 0.54f, 0.905f, 0.085f, 0.008f,
                    fc2[0], fc2[1], fc2[2]);
        }

        // ── Nivel (centro) ──────────────────────────────────────────────────
        renderer.drawRect(0f, 0.915f, 0.24f, 0.085f, 0.05f, 0.05f, 0.07f);
        renderer.drawNumber(nivel, -0.038f, 0.915f, 0.065f, 0.006f,
                0.98f, 0.85f, 0.20f);

        // ── Barra de velocidad / dificultad ─────────────────────────────────
        float pct = (velocidadActual - VELOCIDAD_BASE)
                  / (VELOCIDAD_MAX_LIM - VELOCIDAD_BASE);
        float barW = 0.22f;
        renderer.drawRect(0.28f, 0.915f, barW, 0.025f, 0.15f, 0.15f, 0.15f);
        if (pct > 0.01f) {
            float fillW = barW * pct;
            renderer.drawRect(0.28f - barW * 0.5f + fillW * 0.5f, 0.915f,
                    fillW, 0.022f, 0.98f, 0.45f, 0.10f);
        }

        // Indicador de muerte sobre el pájaro caído
        if (!bird1.vivo) {
            renderer.drawRect(bird1.startX, bird1.y + Bird.ALTO,
                    0.045f, 0.012f, 0.95f, 0.15f, 0.10f);
        }
        if (!bird2.vivo) {
            renderer.drawRect(bird2.startX, bird2.y + Bird.ALTO,
                    0.045f, 0.012f, 0.95f, 0.15f, 0.10f);
        }
    }

    // ── Pantalla de inicio (req 2.4) ─────────────────────────────────────────

    private void dibujarPantallaInicio() {
        float panelW = UN_JUGADOR ? 0.82f : 1.40f;
        renderer.drawRect(0f, 0.09f, panelW, 0.60f, 0.06f, 0.08f, 0.12f);

        // Título "FLAPPY" en 7 segmentos grandes (color dorado)
        renderer.drawStringCentered("FLAPPY", 0f, 0.335f, 0.115f, 0.010f,
                1.0f, 0.88f, 0.14f);
        // Línea decorativa bajo el título
        renderer.drawRect(0f, 0.258f, 0.60f, 0.004f, 0.82f, 0.68f, 0.15f);

        // Pájaro(s) grande(s) animado(s): flota suavemente arriba y abajo
        float pulse = (float) Math.sin(animTimer * 2.8) * 0.013f;
        if (UN_JUGADOR) {
            dibujarMiniBirdGrande(0f, 0.11f + pulse, bird1.color);
        } else {
            dibujarMiniBirdGrande(-0.35f, 0.11f + pulse, bird1.color);
            dibujarMiniBirdGrande( 0.35f, 0.11f + pulse, bird2.color);
        }

        // Indicador de tecla pulsante (brillo oscila con animTimer)
        float blink = 0.50f + 0.50f * (float) Math.sin(animTimer * 3.8);
        renderer.drawRect(0f, -0.125f, UN_JUGADOR ? 0.54f : 1.20f, 0.060f,
                0.07f, 0.09f, 0.13f);
        if (UN_JUGADOR) {
            renderer.drawStringCentered("ESPACIO", 0f, -0.125f, 0.046f, 0.004f,
                    blink, blink * 0.86f, blink * 0.32f);
        } else {
            renderer.drawStringCentered("ESPACIO", -0.32f, -0.125f, 0.046f, 0.004f,
                    blink, blink * 0.86f, blink * 0.32f);
            renderer.drawStringCentered("W", 0.32f, -0.125f, 0.046f, 0.004f,
                    blink * 0.55f, blink * 0.90f, blink);
        }

        // Separador inferior
        renderer.drawRect(0f, -0.205f, 1.05f, 0.005f, 0.48f, 0.50f, 0.55f);
    }

    /** Versión grande del pájaro para pantallas de UI (escala 1.4×). */
    private void dibujarMiniBirdGrande(float x, float y, float[] c) {
        float s = 1.4f;
        float w = Bird.ANCHO * s;
        float h = Bird.ALTO  * s;
        // Ala animada (ligeramente más oscura, detrás del cuerpo)
        float wingSwing = (float) Math.sin(animTimer * 7.0) * 0.008f;
        renderer.drawRect(x, y + wingSwing, w * 0.65f, h * 0.40f,
                c[0] * 0.75f, c[1] * 0.75f, c[2] * 0.75f);
        // Cuerpo
        renderer.drawRect(x, y, w, h, c[0], c[1], c[2]);
        // Pico
        renderer.drawTriangle(x + w * 0.54f, y + 0.005f,
                0.060f, 0.042f, 0f, 1.0f, 0.52f, 0.08f);
        // Ojo blanco + pupila
        renderer.drawCircle(x + w * 0.19f, y + h * 0.24f, 0.022f, 1f, 1f, 1f);
        renderer.drawCircle(x + w * 0.27f, y + h * 0.24f, 0.010f, 0.1f, 0.1f, 0.2f);
    }

    /** Versión pequeña del pájaro para UI (escala 0.55×). */
    private void dibujarMiniBird(float x, float y, float[] c) {
        float s = 0.55f;
        float w = Bird.ANCHO * s;
        float h = Bird.ALTO  * s;
        renderer.drawRect(x, y, w, h, c[0], c[1], c[2]);
        renderer.drawTriangle(x + w * 0.54f, y + 0.005f, 0.028f, 0.020f,
                0f, 1.0f, 0.52f, 0.08f);
        renderer.drawCircle(x + w * 0.18f, y + h * 0.24f, 0.012f,
                1f, 1f, 1f);
        renderer.drawCircle(x + w * 0.26f, y + h * 0.24f, 0.006f,
                0.1f, 0.1f, 0.2f);
    }

    // ── Pantalla de game over (req 2.4) ──────────────────────────────────────

    private void dibujarPantallaGameOver() {
        // Overlay oscuro central
        renderer.drawRect(0f, 0.0f, 2.0f, 0.58f, 0.08f, 0.05f, 0.06f);

        // Encabezado "FIN" en rojo-naranja + línea decorativa
        renderer.drawStringCentered("FIN", 0f, 0.215f, 0.100f, 0.010f,
                0.95f, 0.22f, 0.12f);
        renderer.drawRect(0f, 0.150f, 0.38f, 0.004f, 0.80f, 0.20f, 0.10f);

        if (UN_JUGADOR) {
            // Puntaje centrado y grande
            renderer.drawNumberCentered(bird1.puntaje, 0f, 0.048f, 0.110f, 0.012f,
                    bird1.color[0], bird1.color[1], bird1.color[2]);
        } else {
            // Barra del ganador (o empate)
            int s1 = bird1.puntaje, s2 = bird2.puntaje;
            if (s1 > s2) {
                renderer.drawRect(0f, 0.090f, 0.70f, 0.090f,
                        bird1.color[0], bird1.color[1], bird1.color[2]);
            } else if (s2 > s1) {
                renderer.drawRect(0f, 0.090f, 0.70f, 0.090f,
                        bird2.color[0], bird2.color[1], bird2.color[2]);
            } else {
                renderer.drawRect(-0.18f, 0.090f, 0.35f, 0.080f,
                        bird1.color[0], bird1.color[1], bird1.color[2]);
                renderer.drawRect( 0.18f, 0.090f, 0.35f, 0.080f,
                        bird2.color[0], bird2.color[1], bird2.color[2]);
            }
            // Puntajes finales centrados a cada lado
            renderer.drawNumberCentered(s1, -0.27f, -0.022f, 0.095f, 0.012f,
                    bird1.color[0], bird1.color[1], bird1.color[2]);
            renderer.drawNumberCentered(s2,  0.27f, -0.022f, 0.095f, 0.012f,
                    bird2.color[0], bird2.color[1], bird2.color[2]);
            // Separador vertical central
            renderer.drawRect(0f, -0.022f, 0.010f, 0.085f, 0.80f, 0.80f, 0.80f);
        }

        // Récord de sesión (panel "BEST NNN")
        if (recordPuntaje > 0) {
            float ry = UN_JUGADOR ? -0.108f : -0.162f;
            renderer.drawRect(0f, ry, 0.50f, 0.056f, 0.05f, 0.05f, 0.08f);
            renderer.drawStringCentered("BEST", -0.105f, ry, 0.038f, 0.003f,
                    0.60f, 0.60f, 0.70f);
            renderer.drawNumberCentered(recordPuntaje, 0.125f, ry, 0.046f, 0.005f,
                    0.92f, 0.83f, 0.24f);
        }

        // Línea inferior de referencia visual (instrucción de reinicio en barra de título)
        float lineY = UN_JUGADOR ? -0.210f : -0.258f;
        renderer.drawRect(0f, lineY, 0.92f, 0.005f, 0.50f, 0.50f, 0.55f);
    }

    // ── Título de ventana ────────────────────────────────────────────────────

    private void actualizarTitulo() {
        String titulo;
        if (UN_JUGADOR) {
            titulo = switch (estado) {
                case INICIO    -> "Flappy Bird 1P  |  SPACE para saltar";
                case GAME_OVER -> String.format(
                        "GAME OVER  |  Puntaje: %d  |  SPACE o R para reiniciar",
                        bird1.puntaje);
                case JUGANDO   -> String.format(
                        "Flappy Bird  |  Puntos: %d  |  Nivel %d  |  Vel: %.2f",
                        bird1.puntaje, nivel, velocidadActual);
            };
        } else {
            titulo = switch (estado) {
                case INICIO    -> "Flappy Bird 2P  |  J1: SPACE    J2: W / UP";
                case GAME_OVER -> String.format(
                        "GAME OVER  |  J1: %d  J2: %d  |  SPACE o R para reiniciar",
                        bird1.puntaje, bird2.puntaje);
                case JUGANDO   -> {
                    String e1 = bird1.vivo ? "" : " [MUERTO]";
                    String e2 = bird2.vivo ? "" : " [MUERTO]";
                    yield String.format(
                            "J1: %d%s  |  J2: %d%s  |  Nivel %d  |  Vel: %.2f",
                            bird1.puntaje, e1, bird2.puntaje, e2,
                            nivel, velocidadActual);
                }
            };
        }
        GLFW.glfwSetWindowTitle(window, titulo);
    }

    // ── Limpieza ─────────────────────────────────────────────────────────────

    private void cleanup() {
        renderer.cleanup();
        GLFW.glfwDestroyWindow(window);
        GLFW.glfwTerminate();
    }

    // ════════════════════════════════════════════════════════════════════════
    // Entry point
    // ════════════════════════════════════════════════════════════════════════

    public static void main(String[] args) {
        new AppFlappyBird().run();
    }
}
