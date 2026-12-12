/*
 * scanlines.glsl - líneas de escaneo para Zelda HD (Cerdita de Leyenda).
 * Código propio, licencia MIT (ver ../LICENSE).
 *
 * Solo líneas de escaneo, sin máscara ni curvatura: una banda oscura entre las
 * líneas del juego, en luz lineal para no oscurecer de más. La imagen se
 * escala con píxeles nítidos en horizontal.
 */

#pragma parameter SCAN_STRENGTH "Intensidad"  0.45 0.00 1.00 0.05
#pragma parameter SCAN_SHARP    "Nitidez"     2.00 1.00 6.00 0.25
#pragma parameter SCAN_BOOST    "Brillo"      1.10 0.80 1.60 0.05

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
uniform float SCAN_STRENGTH;
uniform float SCAN_SHARP;
uniform float SCAN_BOOST;
#else
#define SCAN_STRENGTH 0.45
#define SCAN_SHARP    2.00
#define SCAN_BOOST    1.10
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 TextureSize;
uniform vec2 InputSize;
COMPAT_VARYING vec4 TEX0;

void main()
{
    // posición en píxeles del juego
    vec2 p = TEX0.xy * TextureSize;
    // horizontal: centro del píxel (nítido); vertical: centro de la línea
    vec2 uv = (floor(p) + 0.5) / TextureSize;
    vec3 c = COMPAT_TEXTURE(Texture, uv).rgb;
    vec3 lin = c * c;  // gamma 2 aproximada
    // 0 en el centro de la línea, 1 entre dos líneas
    float d = abs(fract(p.y) - 0.5) * 2.0;
    float scan = 1.0 - SCAN_STRENGTH * pow(d, SCAN_SHARP);
    // en pantallas con pocas filas por línea, la banda se suaviza sola
    float rows = OutputSize.y / InputSize.y;
    scan = mix(1.0, scan, clamp(rows - 1.0, 0.0, 1.0));
    lin *= scan * SCAN_BOOST;
    FragColor = vec4(sqrt(clamp(lin, 0.0, 1.0)), 1.0);
}

#endif
