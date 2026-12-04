"""Deterministic CPU references for selected OpenGL course exercises."""

from fractions import Fraction
from math import isclose


def transform(columns, vector):
    """Multiply a mathematical column vector by a matrix stored as columns."""
    return tuple(
        sum(column[row] * weight for column, weight in zip(columns, vector))
        for row in range(4)
    )


def to_window(clip, width, height):
    x, y, _, w = clip
    return ((x / w + 1) * width / 2, (y / w + 1) * height / 2)


def perspective_value(screen_weights, values, clip_w):
    weights = [weight / w for weight, w in zip(screen_weights, clip_w)]
    return sum(weight * value for weight, value in zip(weights, values)) / sum(weights)


def straight_over_premultiplied(source, destination):
    """Composite a straight RGBA source onto a premultiplied RGBA destination."""
    alpha = source[3]
    rgb = tuple(source[i] * alpha + destination[i] * (1 - alpha) for i in range(3))
    return (*rgb, alpha + destination[3] * (1 - alpha))


def rgb_from_srgb(value):
    return value / 12.92 if value <= 0.04045 else ((value + 0.055) / 1.055) ** 2.4


def frame_pts_ns(frame, frames_per_second):
    return frame * 1_000_000_000 // frames_per_second


def divide_up(size, group):
    return (size + group - 1) // group


def main():
    # Week 3, columns of T(3,0,0) * S(2,1,1).
    model = ((2, 0, 0, 0), (0, 1, 0, 0), (0, 0, 1, 0), (3, 0, 0, 1))
    assert transform(model, (1, 0, 0, 1)) == (5, 0, 0, 1)
    assert transform(model, (1, 0, 0, 0)) == (2, 0, 0, 0)

    # Weeks 4–5, viewport and perspective-correct varying.
    assert to_window((1, -1, 0, 2), 800, 600) == (600, 150)
    assert isclose(perspective_value((0.5, 0.5), (0, 1), (1, 2)), 1 / 3)

    # Weeks 6–7, layer order and mip-level counts.
    red = (1, 0, 0, 0.5)
    green = (0, 1, 0, 0.5)
    clear = (0, 0, 0, 0)
    assert straight_over_premultiplied(green, straight_over_premultiplied(red, clear)) == (
        0.25, 0.5, 0, 0.75,
    )
    assert (256).bit_length() == 9
    assert (1024).bit_length() == 11

    # Week 12, sRGB encoded half intensity differs from linear half intensity.
    assert isclose(rgb_from_srgb(0.5), 0.21404114048223255)

    # Weeks 37 and 39, normalized limited-range neutral and fixed timebase.
    assert [Fraction(code - 16, 219) for code in (16, 128, 235)] == [
        0, Fraction(112, 219), 1,
    ]
    assert [frame_pts_ns(n, 30) for n in (0, 1, 29)] == [0, 33_333_333, 966_666_666]

    # Week 46, nonmultiple dimensions still need the full output area covered.
    assert (divide_up(641, 8), divide_up(479, 8)) == (81, 60)
    assert (divide_up(17, 16), divide_up(31, 16)) == (2, 2)

    print("OpenGL CPU references passed: transforms, interpolation, compositing, "
          "mip counts, sRGB, video timebase and compute coverage.")


if __name__ == "__main__":
    main()
