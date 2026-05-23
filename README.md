# Flappy Bird — 2 Jugadores con OpenGL 3.3 (LWJGL / Java)

## Integrantes

| # | Nombre | Rol |
|---|--------|-----|
| 1 | *(tu nombre aquí)* | Desarrollador único |

---

## Controles

| Acción | Jugador 1 | Jugador 2 |
|--------|-----------|-----------|
| Saltar | `SPACE`   | `W` / `↑` |
| Reiniciar (game over) | `SPACE` o `R` | `SPACE` o `R` |
| Salir  | `ESC` | `ESC` |

---

## Compilación y ejecución

### Requisitos
- **Java 17+** en el `PATH`.
- **Maven 3.6+** en el `PATH`.
- Conexión a internet la primera vez (descarga dependencias LWJGL desde Maven Central).

### Windows / Linux

```bash
cd opengl-java-class
mvn clean compile exec:exec
```

### macOS (Intel o Apple Silicon)

```bash
cd opengl-java-class
mvn clean compile exec:exec
```
> En macOS el perfil `mac` del POM activa automáticamente `-XstartOnFirstThread`.

### Cambiar la clase principal sin tocar el POM

```bash
mvn exec:exec -DmainClass=com.graphics.App
```

---

## Descripción de cambios realizados (Primer Parcial)

### 2.1 — Pájaro compuesto por figuras geométricas
El rectángulo simple fue reemplazado por una composición de 5 primitivas OpenGL:

| Parte | Primitiva |
|-------|-----------|
| Cuerpo | `drawRect` (quad) |
| Ala animada | `drawRect` con oscilación senoidal en `wingPhase` |
| Cola | `drawTriangle` (triángulo apuntando hacia atrás) |
| Pico | `drawTriangle` (triángulo apuntando hacia adelante) |
| Ojo + Pupila | `drawCircle` × 2 (triangle fan de 32 segmentos) |

Toda la composición rota coherentemente alrededor del centro del cuerpo usando
la función `rotarOffset()`: se calcula el offset local de cada parte, se rota
con la matriz `[cos, -sin; sin, cos]` aplicada en CPU, y luego se pasa al shader
como `uOffset`. El ángulo se deriva de `atan2(velY, 1.0)` para dar inclinación
natural.

Cuando el pájaro muere, se inclina a **−1.1 rad** y parpadea a 6 Hz mediante
`blinkTimer`.

### 2.2 — Modo de dos jugadores simultáneos
- **Jugador 1** (amarillo, `x = -0.45`): salta con `SPACE`.
- **Jugador 2** (cian, `x = -0.30`): salta con `W` o `↑`.
- Cada `Bird` tiene su propio `y`, `velY`, `vivo`, `puntaje`.
- Las tuberías son compartidas.
- La partida continúa mientras **al menos uno** siga vivo.
- Al morir uno, el otro puede continuar acumulando puntos.
- `estado = GAME_OVER` solo cuando ambos `!vivo`.

### 2.3 — Incremento progresivo de la dificultad
Cada **5 puntos** del jugador con mayor puntaje sube un nivel:

| Parámetro | Base | Incremento/nivel | Techo/suelo |
|-----------|------|-----------------|-------------|
| Velocidad tuberías | 0.62 | +0.08 | 1.40 |
| Tiempo entre tuberías (s) | 1.5 | −0.06 | 0.85 |
| Alto del gap | 0.48 | −0.02 | 0.30 |

El nivel y la velocidad se muestran en:
- **Barra de título** de la ventana (actualización inmediata).
- **HUD** central: dígitos 7 segmentos con el número de nivel.
- **Barra de progreso** naranja (tasa velocidad actual / velocidad máxima).

### 2.4 — Mejora de la interfaz
| Elemento | Detalle |
|----------|---------|
| Fondo degradado | 5 franjas horizontales de azul celeste a azul profundo |
| Nubes parallax | 6 nubes formadas por 3 quads superpuestos; se desplazan al 25 % de la velocidad de las tuberías |
| Suelo | Franja verde + franja café en el borde inferior |
| Caps en tuberías | Rectángulo más ancho y más oscuro en el borde de cada tramo |
| HUD 7 segmentos | `Renderer.drawDigit/drawNumber`; puntajes J1 (izquierda) y J2 (derecha) en color propio |
| Pantalla de inicio | Panel oscuro + mini-pájaros de cada jugador + barra de color por jugador |
| Pantalla de game over | Puntajes finales grandes, barra del ganador en su color, separador central |
| Sonido (javax.sound) | `SoundManager`: salto (pip agudo), punto (acorde), game over (descenso de frecuencia) — todo generado programáticamente en PCM |
| Parpadeo al morir | `blinkTimer` alterna visibilidad cada 80 ms |

---

## Estructura del proyecto

```
src/main/java/com/graphics/
├── AppFlappyBird.java   ← bucle principal, lógica de juego, renderizado orquestado
├── Renderer.java        ← pipeline OpenGL: quad / triángulo / círculo / dígitos 7-seg
├── Bird.java            ← estado de un jugador (posición, velocidad, color, tecla)
├── Pipe.java            ← datos de un obstáculo (x, gapCentroY, gapAlto)
└── SoundManager.java    ← efectos de sonido PCM programáticos
```
