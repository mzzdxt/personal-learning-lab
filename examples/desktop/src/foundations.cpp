#include "gl_lab.hpp"
#include "matrix.hpp"
#include "mesh.hpp"

#include <set>

namespace lab {
namespace {

constexpr int size = 96;
constexpr Pixel background = {12, 24, 40, 255};
constexpr Pixel red = {255, 0, 0, 255};
constexpr Pixel green = {0, 255, 0, 255};
constexpr Pixel blue = {0, 0, 255, 255};
constexpr Pixel yellow = {255, 255, 0, 255};
constexpr std::array<Pixel, 4> palette = {red, green, blue, yellow};

constexpr char simple_vertex[] = R"(
#version 330 core
layout(location = 0) in vec3 position;
void main() {
    gl_Position = vec4(position, 1.0);
}
)";

constexpr char red_fragment[] = R"(
#version 330 core
out vec4 color;
void main() {
    color = vec4(1.0, 0.0, 0.0, 1.0);
}
)";

constexpr char texture_vertex[] = R"(
#version 330 core
layout(location = 0) in vec3 position;
layout(location = 1) in vec2 uv;
uniform mat4 mvp;
out vec2 coordinate;
void main() {
    coordinate = uv;
    gl_Position = mvp * vec4(position, 1.0);
}
)";

constexpr char texture_fragment[] = R"(
#version 330 core
in vec2 coordinate;
uniform sampler2D image;
out vec4 color;
void main() {
    color = texture(image, coordinate);
}
)";

constexpr char bad_vertex[] = R"(
#version 330 core
void main() {
    gl_Position = vec4(0.0)
}
)";

class FourColorTexture {
public:
    FourColorTexture() {
        glGenTextures(1, &name_);
        bind();
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 2, 2, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, palette.data());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    ~FourColorTexture() { glDeleteTextures(1, &name_); }
    FourColorTexture(const FourColorTexture&) = delete;
    FourColorTexture& operator=(const FourColorTexture&) = delete;

    void bind() const {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, name_);
    }

private:
    GLuint name_ = 0;
};

void begin(const Target& target, Pixel clear = background) {
    target.bind();
    glDisable(GL_DITHER);
    glDisable(GL_BLEND);
    glDisable(GL_SCISSOR_TEST);
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glDepthMask(GL_TRUE);
    glClearDepth(1.0);
    set_clear(clear);
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
}

void draw_triangle(const Target& target, bool zero_viewport) {
    const Geometry geometry = {{{{-0.8f, -0.7f, 0.0f}},
                                {{ 0.8f, -0.7f, 0.0f}},
                                {{ 0.0f,  0.8f, 0.0f}}}, {}};
    const Mesh mesh(geometry);
    const Program program(simple_vertex, red_fragment);
    begin(target, zero_viewport ? Pixel{0, 0, 0, 255} : background);
    if (zero_viewport) {
        glViewport(0, 0, 0, 0);
    }
    program.use();
    mesh.draw();
    check_gl("triangle draw");
}

void draw_indexed_quad(const Target& target) {
    const Geometry geometry = {{{{-0.75f, -0.75f, 0}, {0,0}},
                                {{ 0.75f, -0.75f, 0}, {1,0}},
                                {{ 0.75f,  0.75f, 0}, {1,1}},
                                {{-0.75f,  0.75f, 0}, {0,1}}},
                               {0, 1, 2, 0, 2, 3}};
    const Mesh mesh(geometry);
    const Program program(texture_vertex, texture_fragment);
    const FourColorTexture texture;
    begin(target);
    program.use();
    glUniformMatrix4fv(program.uniform("mvp"), 1, GL_FALSE, identity().data());
    glUniform1i(program.uniform("image"), 0);
    texture.bind();
    mesh.draw();
    check_gl("indexed quad draw");
}

void draw_cube(const Target& target, float angle) {
    const Mesh cube(cube_geometry());
    const Program program(texture_vertex, texture_fragment);
    const FourColorTexture texture;
    begin(target);
    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LESS);
    glEnable(GL_CULL_FACE);
    glFrontFace(GL_CCW);
    glCullFace(GL_BACK);
    const Mat4 mvp = perspective(0.92f, 1, 0.1f, 10) * translation(0, 0, -3) *
                     rotation_x(0.28f) * rotation_y(angle) * scale(0.58f, 0.58f, 0.58f);
    program.use();
    glUniformMatrix4fv(program.uniform("mvp"), 1, GL_FALSE, mvp.data());
    glUniform1i(program.uniform("image"), 0);
    texture.bind();
    cube.draw();
    check_gl("textured cube draw");
}

void show_compile_failure(const Target& target) {
    begin(target, {0, 0, 0, 255});
    try {
        const Program broken(bad_vertex, red_fragment);
    } catch (const std::runtime_error& error) {
        const std::string log = error.what();
        const auto newline = log.find('\n');
        require(log.find("Vertex shader compilation failed") == 0 &&
                    newline != std::string::npos && newline + 1 < log.size(),
                "The expected shader compiler log was not captured");
        std::cout << "intentional shader fault:\n" << log << '\n';
        expect_pixel(target.pixel(48, 48), {0, 0, 0, 255}, "invalid_shader.center");
        return;
    }
    throw std::runtime_error("Invalid GLSL was unexpectedly accepted");
}

void self_test(Target& target) {
    draw_triangle(target, false);
    expect_pixel(target.pixel(48, 48), red, "triangle.center");
    expect_pixel(target.pixel(2, 2), background, "triangle.corner");

    draw_indexed_quad(target);
    expect_pixel(target.pixel(24, 24), red, "quad.bottom_left");
    expect_pixel(target.pixel(72, 24), green, "quad.bottom_right");
    expect_pixel(target.pixel(24, 72), blue, "quad.top_left");
    expect_pixel(target.pixel(72, 72), yellow, "quad.top_right");
    expect_pixel(target.pixel(2, 2), background, "quad.corner");

    draw_cube(target, 0.36f);
    const auto first_pose = target.pixels();
    const auto center = target.pixel(48, 48);
    const float depth = target.depth_at(48, 48);
    std::cout << "cube.center=" << center << " depth=" << depth << '\n';
    require(std::find(palette.begin(), palette.end(), center) != palette.end(),
            "Cube center was not sampled from the texture");
    require(depth > 0.0f && depth < 1.0f, "Cube did not write depth");
    expect_pixel(target.pixel(2, 2), background, "cube.corner");
    const std::set<Pixel> rendered_colors(first_pose.begin(), first_pose.end());
    require(rendered_colors.size() == palette.size() + 1, "Cube should show all four texels");

    draw_cube(target, 1.15f);
    const auto rotated = target.pixels();
    std::size_t changed = 0;
    for (std::size_t i = 0; i < first_pose.size(); ++i) {
        if (first_pose[i] != rotated[i]) {
            ++changed;
        }
    }
    std::cout << "cube.changed_pixels_between_poses=" << changed << '\n';
    require(changed > 200, "Different cube poses should modify the frame");

    show_compile_failure(target);

    draw_triangle(target, true);
    expect_pixel(target.pixel(48, 48), {0, 0, 0, 255}, "zero_viewport.center");
    expect_pixel(target.pixel(2, 2), {0, 0, 0, 255}, "zero_viewport.corner");
    GLint viewport[4]{};
    glGetIntegerv(GL_VIEWPORT, viewport);
    std::cout << "intentional viewport fault: " << viewport[2] << 'x' << viewport[3] << '\n';
    require(viewport[2] == 0 && viewport[3] == 0, "The viewport fault was not active");

    std::cout << "PASS foundations\n";
}

}  // namespace
}  // namespace lab

int main(int argc, char** argv) {
    using namespace lab;
    if (argc < 2 || argc > 3) {
        std::cerr << "Usage: foundations self-test | "
                     "(triangle|quad|cube|cube-rotated|bad-shader|zero-viewport) [image.ppm]\n";
        return 2;
    }

    try {
        const Context context;
        context.print();
        Target target(size);
        const std::string mode = argv[1];
        if (mode == "self-test") {
            require(argc == 2, "self-test does not take an output filename");
            self_test(target);
            return 0;
        }
        if (mode == "triangle" || mode == "zero-viewport") {
            draw_triangle(target, mode == "zero-viewport");
        } else if (mode == "quad") {
            draw_indexed_quad(target);
        } else if (mode == "cube" || mode == "cube-rotated") {
            draw_cube(target, mode == "cube" ? 0.36f : 1.15f);
        } else if (mode == "bad-shader") {
            show_compile_failure(target);
        } else {
            throw std::runtime_error("Unknown mode: " + mode);
        }
        const auto center = target.pixel(48, 48);
        std::cout << mode << ".center=" << center << '\n';
        if (argc == 3) {
            target.write_ppm(argv[2]);
        }
    } catch (const std::exception& error) {
        std::cerr << error.what() << '\n';
        return 1;
    }
}
