#pragma once

#include "gl_lab.hpp"

#include <cstddef>

namespace lab {

struct Vertex {
    float position[3];
    float uv[2] = {};
    float normal[3] = {};
};

struct Geometry {
    std::vector<Vertex> vertices;
    std::vector<GLushort> indices;
};

inline Geometry cube_geometry() {
    Geometry cube;
    const Vertex faces[][4] = {
        {{{-1,-1, 1}, {0,0}, {0,0,1}}, {{ 1,-1, 1}, {1,0}, {0,0,1}},
         {{ 1, 1, 1}, {1,1}, {0,0,1}}, {{-1, 1, 1}, {0,1}, {0,0,1}}},
        {{{ 1,-1,-1}, {0,0}, {0,0,-1}}, {{-1,-1,-1}, {1,0}, {0,0,-1}},
         {{-1, 1,-1}, {1,1}, {0,0,-1}}, {{ 1, 1,-1}, {0,1}, {0,0,-1}}},
        {{{ 1,-1, 1}, {0,0}, {1,0,0}}, {{ 1,-1,-1}, {1,0}, {1,0,0}},
         {{ 1, 1,-1}, {1,1}, {1,0,0}}, {{ 1, 1, 1}, {0,1}, {1,0,0}}},
        {{{-1,-1,-1}, {0,0}, {-1,0,0}}, {{-1,-1, 1}, {1,0}, {-1,0,0}},
         {{-1, 1, 1}, {1,1}, {-1,0,0}}, {{-1, 1,-1}, {0,1}, {-1,0,0}}},
        {{{-1, 1, 1}, {0,0}, {0,1,0}}, {{ 1, 1, 1}, {1,0}, {0,1,0}},
         {{ 1, 1,-1}, {1,1}, {0,1,0}}, {{-1, 1,-1}, {0,1}, {0,1,0}}},
        {{{-1,-1,-1}, {0,0}, {0,-1,0}}, {{ 1,-1,-1}, {1,0}, {0,-1,0}},
         {{ 1,-1, 1}, {1,1}, {0,-1,0}}, {{-1,-1, 1}, {0,1}, {0,-1,0}}}
    };
    for (const auto& face : faces) {
        const auto first = static_cast<GLushort>(cube.vertices.size());
        cube.vertices.insert(cube.vertices.end(), face, face + 4);
        for (GLushort index : {0, 1, 2, 0, 2, 3}) {
            cube.indices.push_back(static_cast<GLushort>(first + index));
        }
    }
    return cube;
}

class Mesh {
public:
    explicit Mesh(const Geometry& data)
        : vertex_count_(static_cast<GLsizei>(data.vertices.size())),
          index_count_(static_cast<GLsizei>(data.indices.size())) {
        glGenVertexArrays(1, &vao_);
        glBindVertexArray(vao_);
        glGenBuffers(1, &vbo_);
        glBindBuffer(GL_ARRAY_BUFFER, vbo_);
        glBufferData(GL_ARRAY_BUFFER, data.vertices.size() * sizeof(Vertex),
                     data.vertices.data(), GL_STATIC_DRAW);

        if (index_count_ > 0) {
            glGenBuffers(1, &ebo_);
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo_);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.indices.size() * sizeof(GLushort),
                         data.indices.data(), GL_STATIC_DRAW);
        }

        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex),
                              reinterpret_cast<const void*>(offsetof(Vertex, position)));
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex),
                              reinterpret_cast<const void*>(offsetof(Vertex, uv)));
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(2, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex),
                              reinterpret_cast<const void*>(offsetof(Vertex, normal)));
        glEnableVertexAttribArray(2);
        glBindVertexArray(0);
    }

    ~Mesh() {
        glDeleteVertexArrays(1, &vao_);
        glDeleteBuffers(1, &vbo_);
        glDeleteBuffers(1, &ebo_);
    }

    Mesh(const Mesh&) = delete;
    Mesh& operator=(const Mesh&) = delete;

    void draw() const {
        glBindVertexArray(vao_);
        if (index_count_ > 0) {
            glDrawElements(GL_TRIANGLES, index_count_, GL_UNSIGNED_SHORT, nullptr);
        } else {
            glDrawArrays(GL_TRIANGLES, 0, vertex_count_);
        }
        glBindVertexArray(0);
    }

private:
    GLuint vao_ = 0;
    GLuint vbo_ = 0;
    GLuint ebo_ = 0;
    GLsizei vertex_count_ = 0;
    GLsizei index_count_ = 0;
};

}  // namespace lab
