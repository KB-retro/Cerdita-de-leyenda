/*
 * lcd.glsl - pantalla LCD de portátil para Zelda HD (Cerdita de Leyenda): cada píxel del juego como una celda con su rejilla oscura alrededor y subpíxeles RGB suaves, como la pantalla de una GBA.
 * Código propio, licencia MIT (ver ../LICENSE).
 */

#pragma parameter LCD_GRID     "Rejilla" 0.35 0.00 1.00 0.05
#pragma parameter LCD_RGB      "Subpíxeles RGB" 0.25 0.00 1.00 0.05
#pragma parameter LCD_BRIGHT   "Brillo" 1.15 0.80 1.60 0.05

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
uniform float LCD_GRID;
uniform float LCD_RGB;
uniform float LCD_BRIGHT;
#else
#define LCD_GRID 0.35
#define LCD_RGB 0.25
#define LCD_BRIGHT 1.15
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
    vec3 lin = c * c;
    // tamaño de un píxel del juego en la pantalla: con menos de 3 píxeles reales la rejilla se va apagando
    float px = OutputSize.y / InputSize.y;
    float fuerza = clamp((px - 2.0) / 2.0, 0.0, 1.0);
    vec2 f = fract(p);
    // rejilla: oscurece los bordes de cada celda (1 en el centro)
    vec2 borde = smoothstep(vec2(0.0), vec2(1.5 / px), f) * smoothstep(vec2(0.0), vec2(1.5 / px), 1.0 - f);
    float rejilla = mix(1.0, borde.x * borde.y, LCD_GRID * fuerza);
    // subpíxeles: tres franjas verticales R, G, B dentro de la celda
    float t = f.x * 3.0;
    vec3 sub = vec3(clamp(1.0 - abs(t - 0.5), 0.0, 1.0), clamp(1.0 - abs(t - 1.5), 0.0, 1.0), clamp(1.0 - abs(t - 2.5), 0.0, 1.0));
    vec3 mascara = mix(vec3(1.0), 0.45 + 0.55 * sub * 1.6, LCD_RGB * fuerza);
    lin *= rejilla * mascara * LCD_BRIGHT;
    FragColor = vec4(sqrt(clamp(lin, 0.0, 1.0)), 1.0);
}

#endif
