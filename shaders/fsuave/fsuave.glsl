/*
 * fsuave.glsl - último paso de «Cerebro's Special» (Cerdita de Leyenda): lleva a la pantalla la imagen ya
 * pintada (con filtro lineal), le da un toque suave del color de tele de tubo (como tele.glsl: algo más
 * saturado y cálido, gamma de tubo, negro apenas levantado) y líneas de escaneo suaves, una por fila del juego, más
 * flojas en las zonas claras. Con menos de 3 pixeles de pantalla por fila se van apagando (no darían
 * líneas, solo oscurecerían o harían bandas).
 * Código propio, licencia MIT (ver ../LICENSE).
 */

#pragma parameter FSS_LINEAS "Líneas de escaneo" 0.30 0.00 0.80 0.05
#pragma parameter FSS_SAT    "Saturación (color de tele)" 1.10 0.80 1.60 0.05
#pragma parameter FSS_CALIDO "Calidez (color de tele)" 0.03 0.00 0.20 0.01
#pragma parameter FSS_GAMMA  "Gamma (color de tele)" 1.05 0.80 1.40 0.05
#pragma parameter FSS_NEGRO  "Negro (color de tele)" 0.010 0.000 0.080 0.005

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
uniform float FSS_LINEAS;
uniform float FSS_SAT;
uniform float FSS_CALIDO;
uniform float FSS_GAMMA;
uniform float FSS_NEGRO;
#else
#define FSS_LINEAS 0.30
#define FSS_SAT 1.10
#define FSS_CALIDO 0.03
#define FSS_GAMMA 1.05
#define FSS_NEGRO 0.010
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 OrigTextureSize;
COMPAT_VARYING vec4 TEX0;

void main()
{
    vec3 c = COMPAT_TEXTURE(Texture, TEX0.xy).rgb;
    // toque de color de tele: saturación, calidez, gamma de tubo y negro de fósforo
    float g = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(vec3(g), c, FSS_SAT);
    c *= vec3(1.0 + FSS_CALIDO, 1.0 + FSS_CALIDO * 0.3, 1.0 - FSS_CALIDO);
    c = pow(clamp(c, 0.0, 1.0), vec3(FSS_GAMMA));
    c = FSS_NEGRO + c * (1.0 - FSS_NEGRO);
    float filas = OrigTextureSize.y > 0.0 ? OrigTextureSize.y : 224.0;
    float porFila = OutputSize.y / filas;  // pixeles de pantalla por fila del juego
    float y = TEX0.y * filas;
    float s = sin(3.14159265 * fract(y));  // 0 entre filas, 1 en el centro de la fila
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    float fuerza = FSS_LINEAS * clamp((porFila - 2.0) * 0.5, 0.0, 1.0);
    float oscuro = fuerza * (1.0 - s * s) * (1.0 - 0.45 * l);
    // un poco más de luz para que no quede todo más oscuro
    c = c * (1.0 - oscuro) * (1.0 + fuerza * 0.30);
    FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}

#endif
