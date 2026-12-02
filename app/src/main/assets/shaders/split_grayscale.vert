attribute vec4 aFramePosition;
varying vec2 vTexturePosition;

void main() {
    gl_Position = aFramePosition;
    vTexturePosition = 0.5 * (aFramePosition.xy + vec2(1.0));
}
