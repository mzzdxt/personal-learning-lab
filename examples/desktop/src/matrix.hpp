#pragma once

#include <array>
#include <cmath>

namespace lab {

struct Vec3 { float x, y, z; };
using Mat4 = std::array<float, 16>;

inline Vec3 operator-(Vec3 a, Vec3 b) { return {a.x - b.x, a.y - b.y, a.z - b.z}; }
inline Vec3 operator*(Vec3 a, float scale) { return {a.x * scale, a.y * scale, a.z * scale}; }
inline float dot(Vec3 a, Vec3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
inline Vec3 cross(Vec3 a, Vec3 b) {
    return {a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x};
}
inline Vec3 normalized(Vec3 a) { return a * (1.0f / std::sqrt(dot(a, a))); }

// Columns are contiguous, so data() can be passed to glUniformMatrix4fv.
inline Mat4 identity() {
    return {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
}

inline Mat4 operator*(const Mat4& a, const Mat4& b) {
    Mat4 output{};
    for (std::size_t c = 0; c < 4; ++c) {
        for (std::size_t r = 0; r < 4; ++r) {
            for (std::size_t k = 0; k < 4; ++k) {
                output[c * 4 + r] += a[k * 4 + r] * b[c * 4 + k];
            }
        }
    }
    return output;
}

inline Mat4 translation(float x, float y, float z) {
    auto m = identity();
    m[12] = x;
    m[13] = y;
    m[14] = z;
    return m;
}

inline Mat4 scale(float x, float y, float z) {
    auto m = identity();
    m[0] = x;
    m[5] = y;
    m[10] = z;
    return m;
}

inline Mat4 rotation_x(float a) {
    auto m = identity();
    m[5] = std::cos(a);
    m[6] = std::sin(a);
    m[9] = -m[6];
    m[10] = m[5];
    return m;
}

inline Mat4 rotation_y(float a) {
    auto m = identity();
    m[0] = std::cos(a);
    m[2] = -std::sin(a);
    m[8] = -m[2];
    m[10] = m[0];
    return m;
}

inline Mat4 perspective(float fov_y, float aspect, float near, float far) {
    const float f = 1.0f / std::tan(fov_y * 0.5f);
    Mat4 m{};
    m[0] = f / aspect;
    m[5] = f;
    m[10] = (far + near) / (near - far);
    m[11] = -1.0f;
    m[14] = (2.0f * far * near) / (near - far);
    return m;
}

inline Mat4 look_at(Vec3 eye, Vec3 focus, Vec3 up) {
    const Vec3 forward = normalized(focus - eye);
    const Vec3 right = normalized(cross(forward, up));
    const Vec3 vertical = cross(right, forward);
    return {right.x, vertical.x, -forward.x, 0,
            right.y, vertical.y, -forward.y, 0,
            right.z, vertical.z, -forward.z, 0,
            -dot(right, eye), -dot(vertical, eye), dot(forward, eye), 1};
}

inline Mat4 orthographic(float half_extent, float near, float far) {
    auto m = identity();
    m[0] = 1.0f / half_extent;
    m[5] = m[0];
    m[10] = -2.0f / (far - near);
    m[14] = -(far + near) / (far - near);
    return m;
}

}  // namespace lab
