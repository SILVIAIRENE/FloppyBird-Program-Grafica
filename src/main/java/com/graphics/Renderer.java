package com.graphics;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Encapsula todo el pipeline de renderizado 2D.
 *
 * Geometrías disponibles:
 *   - Quad      → rectángulos (cuerpo, alas, fondo, tuberías, HUD)
 *   - Triángulo → pico y cola del pájaro
 *   - Círculo   → ojo y pupila del pájaro (triangle fan, 32 segmentos)
 *
 * El vertex shader aplica:
 *   1. Rotación local (uRotation) alrededor del origen del shape.
 *   2. Escala (uScale) para ajustar tamaño.
 *   3. Traslación (uOffset) para posicionar en NDC.
 *
 * Esto permite dibujar cualquier forma en cualquier posición/tamaño/ángulo
 * con una sola llamada a glDrawArrays.
 *
 * Pantalla HUD con dígitos 7 segmentos:
 *   drawDigit(d, cx, cy, size, r, g, b) → un dígito.
 *   drawNumber(n, leftX, cy, h, sp, r, g, b) → número completo.
 */
public class Renderer {

    // ── Constantes ──────────────────────────────────────────────────────────

    private static final int CIRCLE_SEGS = 32;

    // ── Objetos OpenGL ───────────────────────────────────────────────────────

    private int program;
    private int vaoQuad,     vboQuad;
    private int vaoTriangle, vboTriangle;
    private int vaoCircle,   vboCircle;

    // ── Ubicaciones de uniforms ──────────────────────────────────────────────

    private int uOffset;
    private int uScale;
    private int uColor;
    private int uRotation;

    // ════════════════════════════════════════════════════════════════════════
    // Inicialización
    // ════════════════════════════════════════════════════════════════════════

    public void init() {
        buildShaders();
        buildQuad();
        buildTriangle();
        buildCircle();
    }

    private void buildShaders() {
        // Vertex: rotación → escala → traslación (todo en NDC).
        String vertSrc = """
            #version 330 core
            layout (location = 0) in vec2 aPos;
            uniform vec2  uOffset;
            uniform vec2  uScale;
            uniform float uRotation;
            void main() {
                float c = cos(uRotation);
                float s = sin(uRotation);
                vec2 rotated = vec2(aPos.x * c - aPos.y * s,
                                   aPos.x * s + aPos.y * c);
                gl_Position = vec4(rotated * uScale + uOffset, 0.0, 1.0);
            }
            """;

        // Fragment: color sólido por objeto.
        String fragSrc = """
            #version 330 core
            uniform vec3 uColor;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(uColor, 1.0);
            }
            """;

        int vs = compileShader(GL20.GL_VERTEX_SHADER,   vertSrc, "Vertex");
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, fragSrc, "Fragment");

        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL20.glLinkProgram(program);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new RuntimeException("Link error: " + GL20.glGetProgramInfoLog(program));
        }

        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        uOffset   = GL20.glGetUniformLocation(program, "uOffset");
        uScale    = GL20.glGetUniformLocation(program, "uScale");
        uColor    = GL20.glGetUniformLocation(program, "uColor");
        uRotation = GL20.glGetUniformLocation(program, "uRotation");
    }

    private int compileShader(int type, String src, String label) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new RuntimeException(label + " compile: " + GL20.glGetShaderInfoLog(id));
        }
        return id;
    }

    // ── Quad: rectángulo unitario centrado en origen (-0.5..0.5) ────────────

    private void buildQuad() {
        float[] v = {
            -0.5f, -0.5f,
             0.5f, -0.5f,
             0.5f,  0.5f,
            -0.5f, -0.5f,
             0.5f,  0.5f,
            -0.5f,  0.5f
        };
        vaoQuad = GL30.glGenVertexArrays();
        vboQuad = GL15.glGenBuffers();
        upload(vaoQuad, vboQuad, v);
    }

    // ── Triángulo: tip en (+0.5, 0), base en x = -0.5 (apunta a la derecha) ─

    private void buildTriangle() {
        float[] v = {
            -0.5f, -0.5f,
             0.5f,  0.0f,
            -0.5f,  0.5f
        };
        vaoTriangle = GL30.glGenVertexArrays();
        vboTriangle = GL15.glGenBuffers();
        upload(vaoTriangle, vboTriangle, v);
    }

    // ── Círculo: triangle fan, radio 0.5, 32 segmentos ──────────────────────

    private void buildCircle() {
        // Centro + (CIRCLE_SEGS+1) puntos en la circunferencia (último = primero para cerrar).
        float[] v = new float[2 * (CIRCLE_SEGS + 2)];
        v[0] = 0.0f;
        v[1] = 0.0f;
        for (int i = 0; i <= CIRCLE_SEGS; i++) {
            double a = 2.0 * Math.PI * i / CIRCLE_SEGS;
            v[2 + i * 2]     = (float) Math.cos(a) * 0.5f;
            v[2 + i * 2 + 1] = (float) Math.sin(a) * 0.5f;
        }
        vaoCircle = GL30.glGenVertexArrays();
        vboCircle = GL15.glGenBuffers();
        upload(vaoCircle, vboCircle, v);
    }

    private void upload(int vao, int vbo, float[] data) {
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer buf = BufferUtils.createFloatBuffer(data.length);
        buf.put(data).flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 2 * Float.BYTES, 0);
        GL20.glEnableVertexAttribArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
    }

    // ════════════════════════════════════════════════════════════════════════
    // API pública de dibujo
    // ════════════════════════════════════════════════════════════════════════

    /** Debe llamarse una vez por frame antes de cualquier draw. */
    public void beginFrame() {
        GL20.glUseProgram(program);
    }

    // ── Rectángulo ───────────────────────────────────────────────────────────

    public void drawRect(float x, float y, float w, float h,
                         float rot, float r, float g, float b) {
        GL30.glBindVertexArray(vaoQuad);
        GL20.glUniform2f(uOffset, x, y);
        GL20.glUniform2f(uScale,  w, h);
        GL20.glUniform1f(uRotation, rot);
        GL20.glUniform3f(uColor, r, g, b);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    /** Sobrecarga sin rotación (rot = 0). */
    public void drawRect(float x, float y, float w, float h,
                         float r, float g, float b) {
        drawRect(x, y, w, h, 0f, r, g, b);
    }

    // ── Triángulo (apunta a la derecha en rot=0) ─────────────────────────────

    public void drawTriangle(float x, float y, float w, float h,
                             float rot, float r, float g, float b) {
        GL30.glBindVertexArray(vaoTriangle);
        GL20.glUniform2f(uOffset, x, y);
        GL20.glUniform2f(uScale,  w, h);
        GL20.glUniform1f(uRotation, rot);
        GL20.glUniform3f(uColor, r, g, b);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    // ── Círculo ──────────────────────────────────────────────────────────────

    public void drawCircle(float x, float y, float radius,
                           float r, float g, float b) {
        GL30.glBindVertexArray(vaoCircle);
        float d = radius * 2.0f;
        GL20.glUniform2f(uOffset, x, y);
        GL20.glUniform2f(uScale,  d, d);
        GL20.glUniform1f(uRotation, 0f);
        GL20.glUniform3f(uColor, r, g, b);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_FAN, 0, CIRCLE_SEGS + 2);
    }

    // ════════════════════════════════════════════════════════════════════════
    // HUD: display de dígitos 7 segmentos
    // ════════════════════════════════════════════════════════════════════════

    /**
     * Mapa de segmentos por dígito.
     * Índices: 0=top, 1=topLeft, 2=topRight, 3=mid, 4=botLeft, 5=botRight, 6=bottom.
     */
    private static final boolean[][] DIGIT_SEGS = {
        {true,  true,  true,  false, true,  true,  true },  // 0
        {false, false, true,  false, false, true,  false},  // 1
        {true,  false, true,  true,  true,  false, true },  // 2
        {true,  false, true,  true,  false, true,  true },  // 3
        {false, true,  true,  true,  false, true,  false},  // 4
        {true,  true,  false, true,  false, true,  true },  // 5
        {true,  true,  false, true,  true,  true,  true },  // 6
        {true,  false, true,  false, false, true,  false},  // 7
        {true,  true,  true,  true,  true,  true,  true },  // 8
        {true,  true,  true,  true,  false, true,  true },  // 9
    };

    /**
     * Mapa de segmentos por letra (A=0 … Z=25).
     * Mismo orden que DIGIT_SEGS: [top, topLeft, topRight, mid, botLeft, botRight, bottom].
     * M/N → como H sin segmento central; R → como P (limitación del display 7-seg).
     */
    private static final boolean[][] LETTER_SEGS = {
        { true,  true,  true,  true,  true,  true,  false}, // A
        { false, true,  false, true,  true,  true,  true }, // B  (como 6)
        { true,  true,  false, false, true,  false, true }, // C
        { false, false, true,  true,  true,  true,  true }, // D  (como d minúscula)
        { true,  true,  false, true,  true,  false, true }, // E
        { true,  true,  false, true,  true,  false, false}, // F
        { true,  true,  false, true,  true,  true,  true }, // G
        { false, true,  true,  true,  true,  true,  false}, // H
        { false, false, true,  false, false, true,  false}, // I  (como 1)
        { false, false, true,  false, true,  true,  true }, // J
        { false, true,  true,  true,  true,  false, false}, // K  (aprox.)
        { false, true,  false, false, true,  false, true }, // L
        { false, true,  true,  false, true,  true,  false}, // M  (H sin medio)
        { false, true,  true,  false, true,  true,  false}, // N  (igual que M)
        { true,  true,  true,  false, true,  true,  true }, // O  (como 0)
        { true,  true,  true,  true,  true,  false, false}, // P
        { true,  true,  true,  true,  false, true,  true }, // Q  (como 9)
        { true,  true,  true,  true,  true,  false, false}, // R  (aprox. como P)
        { true,  true,  false, true,  false, true,  true }, // S  (como 5)
        { false, true,  false, true,  true,  false, true }, // T  (como t minúscula)
        { false, true,  true,  false, true,  true,  true }, // U
        { false, true,  true,  false, true,  true,  true }, // V  (igual que U)
        { false, true,  true,  false, true,  true,  true }, // W  (igual que U)
        { false, true,  true,  true,  true,  true,  false}, // X  (H con medio)
        { false, true,  true,  true,  false, true,  false}, // Y
        { true,  false, true,  true,  true,  false, true }, // Z  (como 2)
    };

    /**
     * Dibuja los 7 segmentos indicados centrados en (cx, cy).
     * Helper compartido por drawDigit y drawChar.
     */
    private void drawSegments(boolean[] s, float cx, float cy, float size,
                              float r, float g, float b) {
        float halfH = size * 0.5f;
        float halfW = size * 0.28f;
        float thick = size * 0.07f;
        float hLen  = halfW * 1.6f;
        float vLen  = halfH * 0.88f;
        float qH    = halfH * 0.5f;
        if (s[0]) drawRect(cx,         cy + halfH,  hLen,  thick, r, g, b);
        if (s[1]) drawRect(cx - halfW, cy + qH,     thick, vLen,  r, g, b);
        if (s[2]) drawRect(cx + halfW, cy + qH,     thick, vLen,  r, g, b);
        if (s[3]) drawRect(cx,         cy,           hLen,  thick, r, g, b);
        if (s[4]) drawRect(cx - halfW, cy - qH,     thick, vLen,  r, g, b);
        if (s[5]) drawRect(cx + halfW, cy - qH,     thick, vLen,  r, g, b);
        if (s[6]) drawRect(cx,         cy - halfH,  hLen,  thick, r, g, b);
    }

    /**
     * Dibuja un dígito (0-9) centrado en (cx, cy).
     *
     * @param size alto total del dígito en NDC.
     */
    public void drawDigit(int d, float cx, float cy, float size,
                          float r, float g, float b) {
        if (d < 0 || d > 9) return;
        drawSegments(DIGIT_SEGS[d], cx, cy, size, r, g, b);
    }

    /**
     * Dibuja un número entero no negativo.
     *
     * @param leftX borde izquierdo del primer dígito.
     * @param cy    centro vertical de los dígitos.
     * @param h     alto de cada dígito.
     * @param sp    espacio adicional entre dígitos.
     */
    public void drawNumber(int n, float leftX, float cy, float h, float sp,
                           float r, float g, float b) {
        String str = String.valueOf(n);
        float step = h * 0.65f + sp;   // avance horizontal por dígito
        for (int i = 0; i < str.length(); i++) {
            int digit = str.charAt(i) - '0';
            drawDigit(digit, leftX + i * step + h * 0.28f, cy, h, r, g, b);
        }
    }

    // ── Texto (letras + dígitos) en estilo 7 segmentos ──────────────────────

    /**
     * Dibuja un carácter individual en estilo 7-segmentos centrado en (cx, cy).
     * Soporta A-Z (insensible a mayúsculas), 0-9 y ' ' (sin dibujar).
     */
    public void drawChar(char c, float cx, float cy, float size,
                         float r, float g, float b) {
        if (c >= '0' && c <= '9') {
            drawSegments(DIGIT_SEGS[c - '0'], cx, cy, size, r, g, b);
        } else {
            int idx = Character.toUpperCase(c) - 'A';
            if (idx >= 0 && idx < LETTER_SEGS.length) {
                drawSegments(LETTER_SEGS[idx], cx, cy, size, r, g, b);
            }
            // ' ' y caracteres no soportados: espacio en blanco → nada dibujado
        }
    }

    /**
     * Dibuja una cadena con borde izquierdo en leftX.
     * La convención de leftX es idéntica a la de drawNumber:
     *   centro del carácter i = leftX + i*step + h*0.28
     */
    public void drawString(String s, float leftX, float cy, float h, float sp,
                           float r, float g, float b) {
        float step = h * 0.65f + sp;
        for (int i = 0; i < s.length(); i++) {
            drawChar(s.charAt(i), leftX + i * step + h * 0.28f, cy, h, r, g, b);
        }
    }

    /**
     * Dibuja una cadena centrada horizontalmente en cx.
     */
    public void drawStringCentered(String s, float cx, float cy, float h, float sp,
                                   float r, float g, float b) {
        float step  = h * 0.65f + sp;
        float leftX = cx - (s.length() - 1) * step * 0.5f - h * 0.28f;
        drawString(s, leftX, cy, h, sp, r, g, b);
    }

    /**
     * Dibuja un entero no negativo centrado horizontalmente en cx.
     */
    public void drawNumberCentered(int n, float cx, float cy, float h, float sp,
                                   float r, float g, float b) {
        drawStringCentered(String.valueOf(n), cx, cy, h, sp, r, g, b);
    }

    // ════════════════════════════════════════════════════════════════════════
    // Limpieza
    // ════════════════════════════════════════════════════════════════════════

    public void cleanup() {
        GL30.glDeleteVertexArrays(vaoQuad);
        GL30.glDeleteVertexArrays(vaoTriangle);
        GL30.glDeleteVertexArrays(vaoCircle);
        GL15.glDeleteBuffers(vboQuad);
        GL15.glDeleteBuffers(vboTriangle);
        GL15.glDeleteBuffers(vboCircle);
        GL20.glDeleteProgram(program);
    }
}
