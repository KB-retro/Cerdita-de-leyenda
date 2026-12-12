/*
 * nitido.glsl - escalado nítido para Zelda HD (Cerdita de Leyenda), en la línea
 * de FSR: un solo paso que amplía con un filtro de 4x4 muestras (Catmull-Rom),
 * limita el resultado a los colores de alrededor para que no salgan halos
 * (anti-ringing) y realza el contraste según el contraste local (más en las
 * zonas suaves, menos en los bordes ya duros).
 * Código propio, licencia MIT (ver ../LICENSE). No es el código de AMD.
 */

#pragma parameter NIT_SHARP "Nitidez" 0.60 0.00 1.00 0.05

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
uniform float NIT_SHARP;
#else
#define NIT_SHARP 0.60
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 TextureSize;
uniform vec2 InputSize;
COMPAT_VARYING vec4 TEX0;

vec3 T(vec2 texel)
{
    return COMPAT_TEXTURE(Texture, (texel + 0.5) / TextureSize).rgb;
}

// pesos de Catmull-Rom para la distancia t (0-1) a la muestra de la izquierda
vec4 Pesos(float t)
{
    float t2 = t * t, t3 = t2 * t;
    return vec4(-0.5 * t3 + t2 - 0.5 * t,
                 1.5 * t3 - 2.5 * t2 + 1.0,
                -1.5 * t3 + 2.0 * t2 + 0.5 * t,
                 0.5 * t3 - 0.5 * t2);
}

float Luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

void main()
{
    vec2 p = TEX0.xy * TextureSize - 0.5;
    vec2 b = floor(p);
    vec2 f = p - b;
    vec4 wx = Pesos(f.x), wy = Pesos(f.y);

    vec3 suma = vec3(0.0);
    vec3 lo = vec3(1.0), hi = vec3(0.0);
    for (int j = 0; j < 4; j++) {
        vec3 fila = vec3(0.0);
        for (int i = 0; i < 4; i++) {
            vec3 c = T(b + vec2(float(i) - 1.0, float(j) - 1.0));
            fila += c * wx[i];
            // los cuatro vecinos más cercanos marcan el rango permitido
            if (i >= 1 && i <= 2 && j >= 1 && j <= 2) {
                lo = min(lo, c);
                hi = max(hi, c);
            }
        }
        suma += fila * wy[j];
    }
    // anti-ringing: dentro del rango de los vecinos
    vec3 c = clamp(suma, lo, hi);

    // realce adaptativo: cruz de vecinos en la imagen del juego
    vec2 q = floor(TEX0.xy * TextureSize);
    vec3 n = T(q + vec2(0.0, -1.0)), s = T(q + vec2(0.0, 1.0));
    vec3 e = T(q + vec2(1.0, 0.0)),  o = T(q + vec2(-1.0, 0.0));
    vec3 m = T(q);
    float lmin = min(Luma(m), min(min(Luma(n), Luma(s)), min(Luma(e), Luma(o))));
    float lmax = max(Luma(m), max(max(Luma(n), Luma(s)), max(Luma(e), Luma(o))));
    // poco contraste local = más realce; mucho = menos (sin halos en los bordes)
    float amp = sqrt(clamp(min(lmin, 1.0 - lmax) / max(lmax, 1e-4), 0.0, 1.0));
    vec3 media = (n + s + e + o) * 0.25;
    vec3 realce = c + (c - media) * (amp * NIT_SHARP);
    FragColor = vec4(clamp(realce, 0.0, 1.0), 1.0);
}

#endif
