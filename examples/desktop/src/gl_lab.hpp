#pragma once

#include <OpenGL/OpenGL.h>
#include <OpenGL/gl3.h>

#include <algorithm>
#include <array>
#include <fstream>
#include <iostream>
#include <stdexcept>
#include <string>
#include <vector>

namespace lab {

inline void require(bool condition, const std::string& message) {
    if (!condition) {
        throw std::runtime_error(message);
    }
}

inline std::string gl_string(GLenum name) {
    const auto* value = glGetString(name);
    return value ? reinterpret_cast<const char*>(value) : "(unavailable)";
}

inline void check_gl(const std::string& step) {
    const GLenum error = glGetError();
    require(error == GL_NO_ERROR, step + " failed with GL error " + std::to_string(error));
}

class Context {
public:
    Context() {
        const CGLPixelFormatAttribute attributes[] = {
            kCGLPFAOpenGLProfile,
            static_cast<CGLPixelFormatAttribute>(kCGLOGLPVersion_3_2_Core),
            kCGLPFAAllowOfflineRenderers,
            static_cast<CGLPixelFormatAttribute>(0)
        };
        CGLPixelFormatObj format = nullptr;
        GLint count = 0;
        CGLError result = CGLChoosePixelFormat(attributes, &format, &count);
        require(result == kCGLNoError && format,
                std::string("CGLChoosePixelFormat: ") + CGLErrorString(result));
        result = CGLCreateContext(format, nullptr, &context_);
        CGLDestroyPixelFormat(format);
        require(result == kCGLNoError && context_,
                std::string("CGLCreateContext: ") + CGLErrorString(result));
        result = CGLSetCurrentContext(context_);
        if (result != kCGLNoError) {
            CGLDestroyContext(context_);
            throw std::runtime_error(std::string("CGLSetCurrentContext: ") + CGLErrorString(result));
        }

        GLint major = 0;
        GLint minor = 0;
        GLint profile = 0;
        glGetIntegerv(GL_MAJOR_VERSION, &major);
        glGetIntegerv(GL_MINOR_VERSION, &minor);
        glGetIntegerv(GL_CONTEXT_PROFILE_MASK, &profile);
        if ((profile & GL_CONTEXT_CORE_PROFILE_BIT) == 0 ||
            major < 3 || (major == 3 && minor < 3)) {
            CGLSetCurrentContext(nullptr);
            CGLDestroyContext(context_);
            throw std::runtime_error("The lab needs an OpenGL 3.3+ Core context");
        }
    }

    ~Context() {
        CGLSetCurrentContext(nullptr);
        CGLDestroyContext(context_);
    }

    Context(const Context&) = delete;
    Context& operator=(const Context&) = delete;

    void print() const {
        std::cout << "GL_VERSION=" << gl_string(GL_VERSION) << '\n'
                  << "GL_RENDERER=" << gl_string(GL_RENDERER) << '\n'
                  << "GLSL_VERSION=" << gl_string(GL_SHADING_LANGUAGE_VERSION) << '\n';
    }

private:
    CGLContextObj context_ = nullptr;
};

inline std::string shader_log(GLuint shader) {
    GLint length = 0;
    glGetShaderiv(shader, GL_INFO_LOG_LENGTH, &length);
    std::string message(static_cast<std::size_t>(std::max(length, 1)), '\0');
    GLsizei written = 0;
    glGetShaderInfoLog(shader, length, &written, message.data());
    message.resize(static_cast<std::size_t>(written));
    return message;
}

class Shader {
public:
    Shader(GLenum stage, const char* source) : name(glCreateShader(stage)) {
        require(name != 0, "glCreateShader returned zero");
        glShaderSource(name, 1, &source, nullptr);
        glCompileShader(name);
        GLint compiled = GL_FALSE;
        glGetShaderiv(name, GL_COMPILE_STATUS, &compiled);
        if (compiled != GL_TRUE) {
            const std::string log = shader_log(name);
            glDeleteShader(name);
            const char* label = stage == GL_VERTEX_SHADER ? "Vertex shader" : "Fragment shader";
            throw std::runtime_error(std::string(label) + " compilation failed:\n" + log);
        }
    }

    ~Shader() { glDeleteShader(name); }
    Shader(const Shader&) = delete;
    Shader& operator=(const Shader&) = delete;

    const GLuint name;
};

class Program {
public:
    Program(const char* vertex_source, const char* fragment_source) {
        const Shader vertex(GL_VERTEX_SHADER, vertex_source);
        const Shader fragment(GL_FRAGMENT_SHADER, fragment_source);
        name_ = glCreateProgram();
        require(name_ != 0, "glCreateProgram returned zero");
        glAttachShader(name_, vertex.name);
        glAttachShader(name_, fragment.name);
        glLinkProgram(name_);
        GLint linked = GL_FALSE;
        glGetProgramiv(name_, GL_LINK_STATUS, &linked);
        if (linked != GL_TRUE) {
            GLint length = 0;
            glGetProgramiv(name_, GL_INFO_LOG_LENGTH, &length);
            std::string message(static_cast<std::size_t>(std::max(length, 1)), '\0');
            GLsizei written = 0;
            glGetProgramInfoLog(name_, length, &written, message.data());
            message.resize(static_cast<std::size_t>(written));
            glDeleteProgram(name_);
            throw std::runtime_error("Program link failed:\n" + message);
        }
    }

    ~Program() { glDeleteProgram(name_); }
    Program(const Program&) = delete;
    Program& operator=(const Program&) = delete;

    void use() const { glUseProgram(name_); }

    GLint uniform(const char* uniform_name) const {
        const GLint location = glGetUniformLocation(name_, uniform_name);
        require(location >= 0, std::string("Active uniform is missing: ") + uniform_name);
        return location;
    }

private:
    GLuint name_ = 0;
};

using Pixel = std::array<unsigned char, 4>;
static_assert(sizeof(Pixel) == 4);

inline std::ostream& operator<<(std::ostream& stream, const Pixel& color) {
    return stream << '(' << static_cast<int>(color[0]) << ','
                  << static_cast<int>(color[1]) << ','
                  << static_cast<int>(color[2]) << ','
                  << static_cast<int>(color[3]) << ')';
}

inline bool similar(Pixel actual, Pixel reference, int tolerance = 2) {
    for (std::size_t i = 0; i < actual.size(); ++i) {
        if (std::abs(static_cast<int>(actual[i]) - reference[i]) > tolerance) {
            return false;
        }
    }
    return true;
}

inline void expect_pixel(Pixel actual, Pixel reference, const std::string& label) {
    std::cout << label << '=' << actual << " expected=" << reference << '\n';
    require(similar(actual, reference), "Unexpected pixel at " + label);
}

inline void set_clear(Pixel color) {
    glClearColor(color[0] / 255.0f, color[1] / 255.0f, color[2] / 255.0f, color[3] / 255.0f);
}

class Target {
public:
    explicit Target(int size) : size(size) {
        glGenFramebuffers(1, &framebuffer);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);

        glGenTextures(1, &color);
        glBindTexture(GL_TEXTURE_2D, color);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, size, size, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);

        glGenRenderbuffers(1, &depth);
        glBindRenderbuffer(GL_RENDERBUFFER, depth);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, size, size);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
        glDrawBuffer(GL_COLOR_ATTACHMENT0);
        glReadBuffer(GL_COLOR_ATTACHMENT0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            release();
            throw std::runtime_error("Color framebuffer is incomplete");
        }
    }

    ~Target() { release(); }
    Target(const Target&) = delete;
    Target& operator=(const Target&) = delete;

    void bind() const {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, size, size);
    }

    Pixel pixel(int x, int y) const {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
        Pixel value{};
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, value.data());
        check_gl("color readback");
        return value;
    }

    float depth_at(int x, int y) const {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
        float value = 0;
        glReadPixels(x, y, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, &value);
        check_gl("depth readback");
        return value;
    }

    std::vector<Pixel> pixels() const {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
        std::vector<Pixel> values(static_cast<std::size_t>(size * size));
        glReadPixels(0, 0, size, size, GL_RGBA, GL_UNSIGNED_BYTE, values.data());
        check_gl("color readback");
        return values;
    }

    void write_ppm(const char* path) const {
        const auto values = pixels();
        std::ofstream output(path, std::ios::binary);
        require(output.is_open(), std::string("Cannot write ") + path);
        output << "P6\n" << size << ' ' << size << "\n255\n";
        for (int y = size - 1; y >= 0; --y) {
            for (int x = 0; x < size; ++x) {
                const auto& pixel = values[static_cast<std::size_t>(y * size + x)];
                output.write(reinterpret_cast<const char*>(pixel.data()), 3);
            }
        }
        output.close();
        require(!output.fail(), std::string("Write failed: ") + path);
        std::cout << "wrote " << path << '\n';
    }

    const int size;

private:
    void release() {
        glDeleteRenderbuffers(1, &depth);
        glDeleteTextures(1, &color);
        glDeleteFramebuffers(1, &framebuffer);
    }

    GLuint framebuffer = 0;
    GLuint color = 0;
    GLuint depth = 0;
};

}  // namespace lab
