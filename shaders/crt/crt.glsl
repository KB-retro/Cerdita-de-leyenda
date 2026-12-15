/*
 * crt.glsl - tele de tubo curva para Zelda HD (Cerdita de Leyenda): pantalla abombada con esquinas
 * redondeadas, líneas de haz que engordan con el brillo (como el haz de electrones de una tele),
 * máscara de fósforo RGB y algo de viñeta. Todo se mezcla en luz lineal y se vuelve a gamma al final.
 * Código propio, licencia MIT (ver ../LICENSE).
 */

#pragma parameter CRT_CURVA    "Curvatura" 1.00 0.00 2.00 0.05
#pragma parameter CRT_ESQUINA  "Esquinas redondeadas" 0.03 0.00 0.10 0.005
#pragma parameter CRT_LINEAS   "Líneas del haz" 0.55 0.00 1.00 0.05
#pragma parameter CRT_MASCARA  "Máscara de fósforo" 0.30 0.00 0.80 0.05
#pragma parameter CRT_NITIDEZ  "Nitidez horizontal" 3.00 1.00 8.00 0.25
#pragma parameter CRT_BRILLO   "Brillo" 1.25 1.00 1.80 0.05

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
uniform float CRT_CURVA;
uniform float CRT_ESQUINA;
uniform float CRT_LINEAS;
uniform float CRT_MASCARA;
uniform float CRT_NITIDEZ;
uniform float CRT_BRILLO;
#else
#define CRT_CURVA 1.00
#define CRT_ESQUINA 0.03
#define CRT_LINEAS 0.55
#define CRT_MASCARA 0.30
#define CRT_NITIDEZ 3.00
#define CRT_BRILLO 1.25
#endif

uniform sampler2D Texture;
uniform vec2 OutputSize;
uniform vec2 TextureSize;
uniform vec2 InputSize;
COMPAT_VARYING vec4 TEX0;

// color de un pixel del juego en luz lineal
vec3 lin(vec2 px)
{
    vec3 c = COMPAT_TEXTURE(Texture, px / TextureSize).rgb;
    return c * c * (0.8 + 0.2 * c);  // ~gamma 2,2 barato
}

// una fila del juego: pixeles nítidos con un paso corto entre uno y el siguiente
vec3 fila(float x, float y)
{
    float xb = x - 0.5;
    float i = floor(xb);
    float t = clamp((xb - i - 0.5) * CRT_NITIDEZ + 0.5, 0.0, 1.0);
    t = t * t * (3.0 - 2.0 * t);
    return mix(lin(vec2(i + 0.5, y)), lin(vec2(i + 1.5, y)), t);
}

// cuánto ilumina el haz de una fila a una distancia d (en filas): más ancho cuanto más brillante
vec3 haz(float d, vec3 c)
{
    vec3 ancho = mix(vec3(0.24), vec3(0.42), sqrt(c));
    vec3 e = d / ancho;
    return exp(-0.5 * e * e) / (2.5066 * ancho);  // en media, la luz de la fila
}

void main()
{
    vec2 tam = InputSize.x > 0.0 ? InputSize : TextureSize;
    // posición en la pantalla de -1 a 1, abombada como el cristal de un tubo
    vec2 uv = TEX0.xy * TextureSize / tam * 2.0 - 1.0;
    vec2 k = vec2(0.030, 0.042) * CRT_CURVA;
    uv *= 1.0 + k * dot(uv, uv) * 1.0;
    uv /= 1.0 + (k.x + k.y) * 0.5;  // que lo curvado siga llenando la pantalla
    vec2 q = uv * 0.5 + 0.5;
    // esquinas redondeadas y fuera del cristal: negro
    vec2 r = abs(uv) - (1.0 - CRT_ESQUINA * 2.0);
    float fuera = length(max(r, 0.0)) - CRT_ESQUINA * 2.0;
    float dentro = 1.0 - smoothstep(-0.004, 0.004, fuera);
    if (dentro <= 0.0 || q.x < 0.0 || q.x > 1.0 || q.y < 0.0 || q.y > 1.0) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 p = q * tam;
    // las dos filas del juego más cercanas y su luz en este punto
    float y0 = floor(p.y - 0.5) + 0.5;
    float d = p.y - y0;
    vec3 c0 = fila(p.x, y0);
    vec3 c1 = fila(p.x, min(y0 + 1.0, tam.y - 0.5));
    vec3 con = c0 * haz(d, c0) + c1 * haz(1.0 - d, c1);
    vec3 plano = mix(c0, c1, smoothstep(0.0, 1.0, d));
    vec3 c = mix(plano, con, CRT_LINEAS);

    // máscara de fósforo: franjas R, G y B de la pantalla real (de 3 pixeles)
    float m = mod(floor(gl_FragCoord.x), 3.0);
    vec3 mascara = m < 0.5 ? vec3(1.0, 0.55, 0.55) : m < 1.5 ? vec3(0.55, 1.0, 0.55) : vec3(0.55, 0.55, 1.0);
    c *= mix(vec3(1.0), mascara * 1.3, CRT_MASCARA);

    // brillo para compensar lo que quitan líneas y máscara, y algo de viñeta
    c *= CRT_BRILLO;
    vec2 v = uv * 0.5;
    c *= 1.0 - 0.35 * dot(v, v);

    c = sqrt(max(c, 0.0));  // a gamma otra vez (~2)
    FragColor = vec4(c * dentro, 1.0);
}

#endif
