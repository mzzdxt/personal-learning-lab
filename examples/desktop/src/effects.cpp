#include "gl_lab.hpp"
#include "mesh.hpp"

namespace lab {
namespace {

constexpr int canvas_size = 17;
constexpr int center = canvas_size / 2;
constexpr Pixel black = {0, 0, 0, 255};

constexpr char fullscreen_vertex[] = R"(
#version 330 core
layout(location = 0) in vec3 position;
void main() {
    gl_Position = vec4(position, 1.0);
}
)";

constexpr char blur_fragment[] = R"(
#version 330 core
uniform sampler2D source;
uniform ivec2 direction;
out vec4 color;

vec4 sampleAt(ivec2 texel) {
    ivec2 last = textureSize(source, 0) - ivec2(1);
    return texelFetch(source, clamp(texel, ivec2(0), last), 0);
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    color = (sampleAt(p - direction) + 2.0 * sampleAt(p) +
             sampleAt(p + direction)) * 0.25;
}
)";

constexpr char blend_fragment[] = R"(
#version 330 core
out vec4 color;
void main() {
    color = vec4(1.0, 1.0, 1.0, 0.5);
}
)";

class Texture2D {
public:
    explicit Texture2D(GLenum format, const Pixel* initial = nullptr) {
        glGenTextures(1, &name);
        bind();
        glTexImage2D(GL_TEXTURE_2D, 0, format, canvas_size, canvas_size, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, initial);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    }

    ~Texture2D() { glDeleteTextures(1, &name); }
    Texture2D(const Texture2D&) = delete;
    Texture2D& operator=(const Texture2D&) = delete;

    void bind() const {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, name);
    }

    GLuint name = 0;
};

class ColorTarget {
public:
    explicit ColorTarget(GLenum format) : color(format) {
        glGenFramebuffers(1, &name_);
        bind();
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.name, 0);
        glDrawBuffer(GL_COLOR_ATTACHMENT0);
        glReadBuffer(GL_COLOR_ATTACHMENT0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            glDeleteFramebuffers(1, &name_);
            throw std::runtime_error("Color-only framebuffer is incomplete");
        }
    }

    ~ColorTarget() { glDeleteFramebuffers(1, &name_); }
    ColorTarget(const ColorTarget&) = delete;
    ColorTarget& operator=(const ColorTarget&) = delete;

    void bind() const {
        glBindFramebuffer(GL_FRAMEBUFFER, name_);
        glViewport(0, 0, canvas_size, canvas_size);
    }

    Pixel pixel(int x, int y) const {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, name_);
        Pixel value{};
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, value.data());
        check_gl("effect pixel readback");
        return value;
    }

    const Texture2D color;

private:
    GLuint name_ = 0;
};

Geometry fullscreen_triangle() {
    return {{{{-1, -1, 0}}, {{3, -1, 0}}, {{-1, 3, 0}}}, {}};
}

std::array<Pixel, canvas_size * canvas_size> samples() {
    std::array<Pixel, canvas_size * canvas_size> result{};
    result.fill(black);
    result[center * canvas_size + center] = {240,0,0,255};
    result[0] = {0,0,240,255};
    return result;
}

void blur_pass(const Mesh& triangle, const Program& program, const Texture2D& source,
               int dx, int dy) {
    program.use();
    source.bind();
    glUniform1i(program.uniform("source"), 0);
    glUniform2i(program.uniform("direction"), dx, dy);
    triangle.draw();
    check_gl("separable blur pass");
}

void verify_blur(const Mesh& full_screen, const char* output) {
    const auto input = samples();
    const Texture2D source(GL_RGBA8, input.data());
    const ColorTarget scratch(GL_RGBA8);
    const Target final_target(canvas_size);
    const Program blur(fullscreen_vertex, blur_fragment);
    glDisable(GL_BLEND);
    glDisable(GL_FRAMEBUFFER_SRGB);

    scratch.bind();
    blur_pass(full_screen, blur, source, 1, 0);
    expect_pixel(scratch.pixel(center, center), {120,0,0,255}, "horizontal.center");
    expect_pixel(scratch.pixel(center + 1, center), {60,0,0,255}, "horizontal.neighbor");
    expect_pixel(scratch.pixel(center, center + 1), black, "horizontal.off_axis");

    final_target.bind();
    blur_pass(full_screen, blur, scratch.color, 0, 1);
    expect_pixel(final_target.pixel(center, center), {60,0,0,255}, "blur.center");
    expect_pixel(final_target.pixel(center - 1, center), {30,0,0,255}, "blur.axis");
    expect_pixel(final_target.pixel(center + 1, center + 1), {15,0,0,255}, "blur.diagonal");
    expect_pixel(final_target.pixel(center, center + 2), black, "blur.outside");
    expect_pixel(final_target.pixel(0, 0), {0,0,135,255}, "blur.clamped_corner");
    expect_pixel(final_target.pixel(canvas_size - 1, 0), black, "blur.opposite_edge");

    if (output) {
        final_target.write_ppm(output);
    }
}

Pixel blended_white(const Mesh& screen, const Program& program, const ColorTarget& target,
                    bool linear_blend) {
    target.bind();
    if (linear_blend) {
        glEnable(GL_FRAMEBUFFER_SRGB);
    } else {
        glDisable(GL_FRAMEBUFFER_SRGB);
    }
    set_clear(black);
    glClear(GL_COLOR_BUFFER_BIT);
    glEnable(GL_BLEND);
    glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
    program.use();
    screen.draw();
    check_gl("blend pass");
    const auto value = target.pixel(center, center);
    glDisable(GL_BLEND);
    glDisable(GL_FRAMEBUFFER_SRGB);
    return value;
}

void verify_composite(const Mesh& full_screen) {
    const ColorTarget target(GL_SRGB8_ALPHA8);
    const Program program(fullscreen_vertex, blend_fragment);
    expect_pixel(blended_white(full_screen, program, target, false), {128,128,128,255}, "blend.encoded_bytes");
    expect_pixel(blended_white(full_screen, program, target, true), {188,188,188,255}, "blend.linear_light");
}

}  // namespace
}  // namespace lab

int main(int argc, char** argv) {
    using namespace lab;
    if (argc < 2 || argc > 3 || std::string(argv[1]) != "self-test") {
        std::cerr << "Usage: effects self-test [blur.ppm]\n";
        return 2;
    }

    try {
        const Context context;
        context.print();
        glDisable(GL_DITHER);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_SCISSOR_TEST);
        const Mesh rectangle(fullscreen_triangle());
        verify_blur(rectangle, argc == 3 ? argv[2] : nullptr);
        verify_composite(rectangle);
        std::cout << "PASS effects\n";
    } catch (const std::exception& error) {
        std::cerr << error.what() << '\n';
        return 1;
    }
}
