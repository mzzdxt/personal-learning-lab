precision highp float;

uniform sampler2D uInputTexture;
uniform vec3 uLumaWeights;
varying vec2 vTexturePosition;

void main() {
    vec4 color = texture2D(uInputTexture, vTexturePosition);
    if (vTexturePosition.x >= 0.5) {
        float gray = dot(color.rgb, uLumaWeights);
        color.rgb = vec3(gray);
    }
    gl_FragColor = color;
}
