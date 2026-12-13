/*
 * suave.glsl - suavizado de pixel art para Zelda HD (Cerdita de Leyenda): redondea en diagonal las esquinas de escalera de los sprites y fondos (cuando dos vecinos en ángulo coinciden y el resto no, como EPX/Scale2x pero continuo) sin emborronar el resto.
 * Código propio, licencia MIT (ver ../LICENSE).
 */

#pragma parameter SUAVE_FUERZA "Suavizado" 1.00 0.00 1.00 0.10
#pragma parameter SUAVE_UMBRAL "Igualdad de colores" 0.10 0.01 0.30 0.01

#if defined(VERTEX)

#if __VERSION__ >= 130
#define COMPAT_VARYING out
#define COMPAT_ATTRIBUTE in
#else
#define COMPAT_VARYING varying
#define COMPAT_ATTRIBUTE attribute
#endif

COMPAT_ATTRIBUTE vec4 VertexCoord;
COMPAT_ATTRIBUTE vec4 COLOR;
COMPAT_ATTRIBUTE vec4 TexCoord;
COMPAT_VARYING vec4 COL0;
COMPAT_VARYING vec4 TEX0;

uniform mat4 MVPMatrix;

void main()
{
    gl_Position = VertexCoord.x * MVPMatrix[0] + VertexCoord.y * MVPMatrix[1]
                + VertexCoord.z * MVPMatrix[2] + VertexCoord.w * MVPMatrix[3];
    COL0 = COLOR;
    TEX0.xy = TexCoord.xy;
}

#elif defined(FRAGMENT)

#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif

#if __VERSION__ >= 130
#define COMPAT_VARYING in
#define COMPAT_TEXTURE texture
out vec4 FragColor;
#else
#define COMPAT_VARYING varying
#define COMPAT_TEXTURE texture2D
#define FragColor gl_FragColor
#endif

#ifdef PARAMETER_UNIFORM
uniform float SUAVE_FUERZA;
uniform float SUAVE_UMBRAL;
#else
#define SUAVE_FUERZA 1.00
#define SUAVE_UMBRAL 0.10
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 TextureSize;
uniform vec2 InputSize;
COMPAT_VARYING vec4 TEX0;

vec3 T(vec2 p) { return COMPAT_TEXTURE(Texture, (p + 0.5) / TextureSize).rgb; }
bool igual(vec3 a, vec3 b) { vec3 d = abs(a - b); return max(d.r, max(d.g, d.b)) < SUAVE_UMBRAL; }

void main()
{
    vec2 p = TEX0.xy * TextureSize;
    vec2 i = floor(p), f = fract(p);
    vec3 E = T(i);
    vec3 B = T(i + vec2(0.0, -1.0)), D = T(i + vec2(-1.0, 0.0)), F = T(i + vec2(1.0, 0.0)), H = T(i + vec2(0.0, 1.0));
    vec3 c = E;
    // cuadrante del píxel donde cae este punto y sus dos vecinos de esa esquina
    vec2 q = step(vec2(0.5), f);                       // 0 izquierda/arriba, 1 derecha/abajo
    vec3 V = q.y < 0.5 ? B : H;                        // vecino vertical
    vec3 W = q.x < 0.5 ? D : F;                        // vecino horizontal
    vec3 Vo = q.y < 0.5 ? H : B, Wo = q.x < 0.5 ? F : D; // los opuestos
    if (igual(V, W) && !igual(V, E) && !igual(V, Wo) && !igual(W, Vo)) {
        // esquina: distancia en diagonal desde la punta del píxel; la parte de fuera de la diagonal
        // toma el color de los vecinos, con borde suave de un píxel de pantalla
        vec2 g = mix(f, 1.0 - f, q);                   // 0 en la esquina de ese cuadrante
        float s = g.x + g.y;                           // 0 en la punta, 1 en el centro
        float px = InputSize.y / OutputSize.y;         // un píxel de pantalla en unidades del juego
        float k = 1.0 - smoothstep(0.5 - px, 0.5 + px, s);
        c = mix(E, V, k * SUAVE_FUERZA);
    }
    FragColor = vec4(c, 1.0);
}

#endif
