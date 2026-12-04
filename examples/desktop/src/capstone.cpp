#include "gl_lab.hpp"
#include "matrix.hpp"
#include "mesh.hpp"

namespace lab {
namespace {

constexpr int frame_size = 160;
constexpr int shadow_size = 256;
constexpr Pixel background = {19, 28, 43, 255};
constexpr Vec3 camera = {3.5f, 2.9f, 5.8f};
constexpr Vec3 light = {-3, 6, 3};

constexpr char depth_vertex[] = R"(
#version 330 core
layout(location = 0) in vec3 position;
uniform mat4 model;
uniform mat4 lightViewProjection;
void main() {
    gl_Position = lightViewProjection * model * vec4(position, 1.0);
}
)";

constexpr char depth_fragment[] = R"(
#version 330 core
void main() {}
)";

constexpr char lit_vertex[] = R"(
#version 330 core
layout(location = 0) in vec3 position;
layout(location = 2) in vec3 normal;
uniform mat4 model;
uniform mat4 viewProjection;
uniform mat4 lightViewProjection;
out vec3 worldPosition;
out vec3 worldNormal;
out vec4 lightClip;
void main() {
    vec4 world = model * vec4(position, 1.0);
    worldPosition = world.xyz;
    worldNormal = transpose(inverse(mat3(model))) * normal;
    lightClip = lightViewProjection * world;
    gl_Position = viewProjection * world;
}
)";

constexpr char lit_fragment[] = R"(
#version 330 core
in vec3 worldPosition;
in vec3 worldNormal;
in vec4 lightClip;
uniform sampler2D shadowMap;
uniform vec3 eye;
uniform vec3 lightDirection;
uniform vec3 baseColor;
uniform float metalness;
uniform float roughness;
uniform float biasScale;
uniform int debugMode;
uniform bool shadowsEnabled;
out vec4 color;
const float pi = 3.14159265359;

float visibility(vec3 normal, vec3 lightDir) {
    vec3 projected = (lightClip.xyz / lightClip.w) * 0.5 + 0.5;
    if (any(lessThan(projected, vec3(0.0))) || any(greaterThan(projected, vec3(1.0)))) {
        return 1.0;
    }
    vec2 texel = 1.0 / vec2(textureSize(shadowMap, 0));
    float bias = biasScale * max(0.004, 0.020 * (1.0 - max(dot(normal, lightDir), 0.0)));
    float total = 0.0;
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            float depth = texture(shadowMap, projected.xy + vec2(x, y) * texel).r;
            total += (projected.z - bias <= depth) ? 1.0 : 0.0;
        }
    }
    return total / 9.0;
}

float distributionGGX(float noH, float r) {
    float a = r * r;
    float a2 = a * a;
    float denominator = noH * noH * (a2 - 1.0) + 1.0;
    return a2 / (pi * denominator * denominator);
}

float geometrySchlick(float noX, float r) {
    float k = (r + 1.0) * (r + 1.0) / 8.0;
    return noX / (noX * (1.0 - k) + k);
}

vec3 linearToSRGB(vec3 value) {
    vec3 high = 1.055 * pow(value, vec3(1.0 / 2.4)) - 0.055;
    return mix(high, 12.92 * value, lessThanEqual(value, vec3(0.0031308)));
}

void main() {
    vec3 n = normalize(worldNormal);
    vec3 l = normalize(lightDirection);
    float shade = shadowsEnabled ? visibility(n, l) : 1.0;
    if (debugMode == 1) {
        color = vec4(n * 0.5 + 0.5, 1.0);
        return;
    }
    if (debugMode == 2) {
        color = vec4(vec3(shade), 1.0);
        return;
    }

    vec3 v = normalize(eye - worldPosition);
    vec3 h = normalize(v + l);
    float noV = max(dot(n, v), 0.0);
    float noL = max(dot(n, l), 0.0);
    float noH = max(dot(n, h), 0.0);
    float voH = max(dot(v, h), 0.0);
    float r = clamp(roughness, 0.045, 1.0);
    vec3 f0 = mix(vec3(0.04), baseColor, metalness);
    vec3 f = f0 + (1.0 - f0) * pow(1.0 - voH, 5.0);
    float d = distributionGGX(noH, r);
    float g = geometrySchlick(noV, r) * geometrySchlick(noL, r);
    vec3 specular = d * g * f / max(4.0 * noV * noL, 0.001);
    vec3 diffuse = (1.0 - f) * (1.0 - metalness) * baseColor / pi;
    vec3 directLight = vec3(4.0, 3.8, 3.5) * noL * shade;
    vec3 linear = 0.06 * baseColor + (diffuse + specular) * directLight;
    vec3 mapped = linear / (linear + vec3(1.0));
    color = vec4(linearToSRGB(mapped), 1.0);
}
)";

class ShadowMap {
public:
    ShadowMap() {
        glGenFramebuffers(1, &framebuffer_);
        glGenTextures(1, &texture_);
        glBindTexture(GL_TEXTURE_2D, texture_);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, shadow_size, shadow_size, 0,
                     GL_DEPTH_COMPONENT, GL_UNSIGNED_INT, nullptr);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER);
        constexpr GLfloat border[] = {1, 1, 1, 1};
        glTexParameterfv(GL_TEXTURE_2D, GL_TEXTURE_BORDER_COLOR, border);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer_);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, texture_, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            release();
            throw std::runtime_error("Depth-only framebuffer is incomplete");
        }
    }

    ~ShadowMap() { release(); }
    ShadowMap(const ShadowMap&) = delete;
    ShadowMap& operator=(const ShadowMap&) = delete;

    void bind_for_draw() const {
        glBindTexture(GL_TEXTURE_2D, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer_);
        glViewport(0, 0, shadow_size, shadow_size);
    }

    void bind_for_sampling() const {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture_);
    }

    std::vector<float> read_depth() const {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer_);
        std::vector<float> values(shadow_size * shadow_size);
        glReadPixels(0, 0, shadow_size, shadow_size, GL_DEPTH_COMPONENT, GL_FLOAT, values.data());
        check_gl("shadow-map depth readback");
        return values;
    }

    void write_pgm(const char* path) const {
        const auto values = read_depth();
        std::ofstream output(path, std::ios::binary);
        require(output.is_open(), std::string("Cannot write ") + path);
        output << "P5\n" << shadow_size << ' ' << shadow_size << "\n255\n";
        for (int y = shadow_size - 1; y >= 0; --y) {
            for (int x = 0; x < shadow_size; ++x) {
                const auto value = static_cast<unsigned char>(
                    std::lround(values[static_cast<std::size_t>(y * shadow_size + x)] * 255.0f));
                output.write(reinterpret_cast<const char*>(&value), 1);
            }
        }
        output.close();
        require(!output.fail(), std::string("Write failed: ") + path);
        std::cout << "wrote " << path << '\n';
    }

private:
    void release() {
        glDeleteTextures(1, &texture_);
        glDeleteFramebuffers(1, &framebuffer_);
    }

    GLuint framebuffer_ = 0;
    GLuint texture_ = 0;
};

struct Object {
    const Mesh& mesh;
    Mat4 model;
    Vec3 base_color;
    float metalness;
    float roughness;
};

void set_matrix(const Program& program, const char* name, const Mat4& matrix) {
    glUniformMatrix4fv(program.uniform(name), 1, GL_FALSE, matrix.data());
}

void set_vector(const Program& program, const char* name, Vec3 value) {
    glUniform3f(program.uniform(name), value.x, value.y, value.z);
}

Geometry floor_geometry() {
    return {{{{-4,0, 4}, {0,0}, {0,1,0}}, {{ 4,0, 4}, {1,0}, {0,1,0}},
             {{ 4,0,-4}, {1,1}, {0,1,0}}, {{-4,0,-4}, {0,1}, {0,1,0}}},
            {0, 1, 2, 0, 2, 3}};
}

class Scene {
public:
    Scene() : floor_(floor_geometry()), cube_(cube_geometry()),
              depth_program_(depth_vertex, depth_fragment),
              lit_program_(lit_vertex, lit_fragment),
              objects_{{{floor_, identity(), {0.31f,0.35f,0.39f}, 0.0f, 0.85f},
                        {cube_, translation(-0.5f,0.66f,0.0f) * rotation_y(0.24f) *
                                    scale(0.70f,0.66f,0.60f), {0.7f,0.25f,0.08f}, 0.0f, 0.42f},
                        {cube_, translation(1.3f,0.32f,0.7f) * rotation_y(-0.4f) *
                                    scale(0.37f,0.32f,0.37f), {0.62f,0.72f,0.78f}, 0.88f, 0.28f}}} {}

    void render_shadow_map() const {
        shadow_.bind_for_draw();
        glDisable(GL_SCISSOR_TEST);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(GL_TRUE);
        glDepthFunc(GL_LESS);
        glDisable(GL_CULL_FACE);
        glClearDepth(1.0);
        glClear(GL_DEPTH_BUFFER_BIT);
        depth_program_.use();
        set_matrix(depth_program_, "lightViewProjection", light_view_projection_);
        for (const auto& object : objects_) {
            set_matrix(depth_program_, "model", object.model);
            object.mesh.draw();
        }
        check_gl("depth pass");
    }

    void render(const Target& target, int debug_mode, bool use_shadows, float bias_scale = 1.0f) const {
        target.bind();
        glDisable(GL_DITHER);
        glDisable(GL_BLEND);
        glDisable(GL_FRAMEBUFFER_SRGB);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(GL_TRUE);
        glDepthFunc(GL_LESS);
        set_clear(background);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        lit_program_.use();
        set_matrix(lit_program_, "viewProjection", perspective(0.88f, 1.0f, 0.1f, 20.0f) *
                                                  look_at(camera, {0,0.25f,0}, {0,1,0}));
        set_matrix(lit_program_, "lightViewProjection", light_view_projection_);
        set_vector(lit_program_, "eye", camera);
        set_vector(lit_program_, "lightDirection", normalized(light));
        glUniform1i(lit_program_.uniform("shadowMap"), 0);
        glUniform1i(lit_program_.uniform("debugMode"), debug_mode);
        glUniform1i(lit_program_.uniform("shadowsEnabled"), use_shadows ? 1 : 0);
        glUniform1f(lit_program_.uniform("biasScale"), bias_scale);
        shadow_.bind_for_sampling();
        for (const auto& object : objects_) {
            set_matrix(lit_program_, "model", object.model);
            set_vector(lit_program_, "baseColor", object.base_color);
            glUniform1f(lit_program_.uniform("metalness"), object.metalness);
            glUniform1f(lit_program_.uniform("roughness"), object.roughness);
            object.mesh.draw();
        }
        check_gl("color pass");
    }

    const ShadowMap& shadow_map() const { return shadow_; }

private:
    const Mesh floor_;
    const Mesh cube_;
    const Program depth_program_;
    const Program lit_program_;
    const ShadowMap shadow_;
    const Mat4 light_view_projection_ = orthographic(5, 0.1f, 14) *
                                        look_at(light, {0,0,0}, {0,1,0});
    const std::array<Object, 3> objects_;
};

void verify(const Scene& scene, const Target& target) {
    const auto depth = scene.shadow_map().read_depth();
    const auto limits = std::minmax_element(depth.begin(), depth.end());
    std::cout << "shadow attachment min=" << *limits.first << " max=" << *limits.second << '\n';
    require(*limits.first > 0.0f && *limits.first < 0.9f && *limits.second == 1.0f,
            "Depth pass should contain geometry and untouched depth");

    scene.render(target, 1, true);
    const auto normals = target.pixels();
    const auto floor_pixels = std::count_if(normals.begin(), normals.end(), [](Pixel p) {
        return similar(p, {128, 255, 128, 255});
    });
    std::cout << "normal-debug floor pixels=" << floor_pixels << '\n';
    require(floor_pixels > 100, "Normal debug view should expose the floor");

    scene.render(target, 2, true);
    const auto visibility = target.pixels();
    const auto shadow_pixels = std::count(visibility.begin(), visibility.end(), Pixel{0,0,0,255});
    const auto fully_lit_pixels = std::count(visibility.begin(), visibility.end(), Pixel{255,255,255,255});
    std::cout << "visibility-debug occluded=" << shadow_pixels << " lit=" << fully_lit_pixels << '\n';
    require(shadow_pixels > 25 && fully_lit_pixels > 100, "Visibility should include both lit and shadowed pixels");

    scene.render(target, 2, true, 0.125f);
    const auto low_bias = target.pixels();
    const auto low_bias_lit = std::count(low_bias.begin(), low_bias.end(), Pixel{255,255,255,255});
    std::cout << "low-bias visibility fully lit pixels=" << low_bias_lit << '\n';
    require(low_bias_lit < fully_lit_pixels / 2,
            "Lowering the bias should reproduce false self-occlusion in this fixture");

    scene.render(target, 0, true);
    const auto shaded = target.pixels();
    scene.render(target, 0, false);
    const auto unshadowed = target.pixels();
    std::size_t darker = 0;
    for (std::size_t i = 0; i < shaded.size(); ++i) {
        require(shaded[i][0] <= unshadowed[i][0] && shaded[i][1] <= unshadowed[i][1] &&
                    shaded[i][2] <= unshadowed[i][2],
                "Enabling shadows unexpectedly increased a color channel");
        if (shaded[i][0] + 12 < unshadowed[i][0]) {
            ++darker;
        }
    }
    std::cout << "color-pass significantly darker pixels=" << darker << '\n';
    require(darker > 25, "Shadows should alter the shaded image");
    expect_pixel(target.pixel(2, frame_size - 3), background, "scene.background");
    std::cout << "PASS capstone\n";
}

}  // namespace
}  // namespace lab

int main(int argc, char** argv) {
    using namespace lab;
    if (argc < 2 || argc > 3) {
        std::cerr << "Usage: capstone self-test | "
                     "(lit|no-shadow|normals|visibility|low-bias) [image.ppm] | shadow-map depth.pgm\n";
        return 2;
    }

    try {
        const Context context;
        context.print();
        const Target target(frame_size);
        const Scene scene;
        scene.render_shadow_map();
        const std::string mode = argv[1];
        if (mode == "self-test") {
            require(argc == 2, "self-test does not take an output filename");
            verify(scene, target);
            return 0;
        }
        if (mode == "shadow-map") {
            require(argc == 3, "shadow-map requires a PGM output filename");
            scene.shadow_map().write_pgm(argv[2]);
            return 0;
        }

        const bool low_bias = mode == "low-bias";
        const int debug_mode = mode == "normals" ? 1 : mode == "visibility" || low_bias ? 2 : 0;
        require(debug_mode != 0 || mode == "lit" || mode == "no-shadow", "Unknown mode: " + mode);
        scene.render(target, debug_mode, mode != "no-shadow", low_bias ? 0.125f : 1.0f);
        const auto center = target.pixel(frame_size / 2, frame_size / 2);
        std::cout << mode << ".center=" << center << '\n';
        if (argc == 3) {
            target.write_ppm(argv[2]);
        }
    } catch (const std::exception& error) {
        std::cerr << error.what() << '\n';
        return 1;
    }
}
