/*
 * tele.glsl - color de tele de tubo para Zelda HD (Cerdita de Leyenda): colores algo más cálidos y saturados, negros un poco levantados y gamma de CRT, sin líneas ni curvatura; píxeles nítidos.
 * Código propio, licencia MIT (ver ../LICENSE).
 */

#pragma parameter TELE_SAT     "Saturación" 1.20 0.80 1.60 0.05
#pragma parameter TELE_CALIDO  "Calidez" 0.06 0.00 0.20 0.01
#pragma parameter TELE_GAMMA   "Gamma" 1.10 0.80 1.40 0.05
#pragma parameter TELE_NEGRO   "Negro" 0.02 0.00 0.08 0.01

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
uniform float TELE_SAT;
uniform float TELE_CALIDO;
uniform float TELE_GAMMA;
uniform float TELE_NEGRO;
#else
#define TELE_SAT 1.20
#define TELE_CALIDO 0.06
#define TELE_GAMMA 1.10
#define TELE_NEGRO 0.02
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 TextureSize;
uniform vec2 InputSize;
COMPAT_VARYING vec4 TEX0;

void main()
{
    vec2 p = TEX0.xy * TextureSize;
    vec3 c = COMPAT_TEXTURE(Texture, (floor(p) + 0.5) / TextureSize).rgb;
    // saturación alrededor de la luminancia
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(vec3(l), c, TELE_SAT);
    // calidez: un poco más de rojo y menos de azul
    c *= vec3(1.0 + TELE_CALIDO, 1.0 + TELE_CALIDO * 0.3, 1.0 - TELE_CALIDO);
    c = clamp(c, 0.0, 1.0);
    // gamma de tubo y negro algo levantado (el fósforo nunca era negro del todo)
    c = pow(c, vec3(TELE_GAMMA));
    c = TELE_NEGRO + c * (1.0 - TELE_NEGRO);
    FragColor = vec4(c, 1.0);
}

#endif
