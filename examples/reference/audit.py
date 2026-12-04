"""Check publication coverage, chapter structure, and internal Markdown links."""

import argparse
from pathlib import Path
import re


PHASES = (
    "01-pipeline.md", "02-resources.md", "03-effects.md", "04-rendering.md",
    "05-android.md", "06-performance.md", "07-capstones.md",
)
CHAPTER = re.compile(r'^<a name="w(\d+)"></a>\s*\n+## 第 (\d+) 周 ([^\n]+)', re.M)
INTERNAL_LINK = re.compile(r"\]\(([^)\s]+)\)")


def markdown_files(root):
    yield root / "README.md"
    yield from sorted((root / "docs").rglob("*.md"))
    for group in ("reference", "desktop", "android"):
        yield from sorted(
            path for path in (root / "examples" / group).rglob("*.md")
            if ".build" not in path.relative_to(root).parts
        )


def check(root, through):
    total_questions = 0
    chapters = {}
    for index, name in enumerate(PHASES[:through // 8]):
        file = root / "docs" / "lessons" / name
        text = file.read_text()
        sections = list(CHAPTER.finditer(text))
        expected = list(range(index * 8 + 1, index * 8 + 9))
        assert [int(match[1]) for match in sections] == expected, file
        for pos, match in enumerate(sections):
            number = int(match[1])
            assert number == int(match[2]), f"{file}: inconsistent anchor w{number:02}"
            end = sections[pos + 1].start() if pos + 1 < len(sections) else len(text)
            body = text[match.end():end]
            for label in ("知识点", "例题与实验", "学习技巧", "练习", "验收"):
                assert f"**{label}**" in body, f"{file}: w{number:02} lacks {label}"
            exercise, answer = body.split("<details>", 1)
            q = re.findall(r"^(\d+)\. (?:基础|应用)。", exercise, re.M)
            a = re.findall(r"^(\d+)\. ", answer, re.M)
            assert len(q) >= 2 and a == q, f"{file}: w{number:02} exercise mismatch"
            assert answer.count("</details>") == 1, (file, number)
            total_questions += len(q)
            chapters[number] = (file.name, match[3])

    roadmap = (root / "docs/roadmap.md").read_text()
    for number, (name, title) in chapters.items():
        assert f"[第 {number} 周 {title}](lessons/{name}#w{number:02})" in roadmap
    if through == 56:
        coverage = (root / "docs/coverage.md").read_text()
        rows = re.findall(r"^\| \[(\d{2})\]\(lessons/([^#)]+)#w(\d{2})\)", coverage, re.M)
        assert [(int(n), name, int(anchor)) for n, name, anchor in rows] == [
            (number, name, number) for number, (name, _) in chapters.items()
        ], "Coverage rows must match the original 56-week schedule."

    link_count = 0
    for page in markdown_files(root):
        for ref in INTERNAL_LINK.findall(page.read_text()):
            if "://" in ref or ref.startswith("mailto:"):
                continue
            relative, _, anchor = ref.partition("#")
            target = (page.parent / relative).resolve() if relative else page
            assert target.is_file(), f"{page}: missing {ref}"
            if anchor:
                target_text = target.read_text()
                heading_slugs = {
                    re.sub(r"[^\w\s-]", "", title.lower()).replace(" ", "-")
                    for title in re.findall(r"^#+ (.+)$", target_text, re.M)
                }
                assert (
                    f'<a name="{anchor}"></a>' in target_text or anchor in heading_slugs
                ), f"{page}: missing anchor {ref}"
            link_count += 1
    print(f"Course audit passed: {len(chapters)} chapters, {total_questions} exercises "
          f"with matching answers, {link_count} internal links.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--through", type=int, choices=range(8, 57, 8), default=56)
    args = parser.parse_args()
    check(Path(__file__).resolve().parents[2], args.through)
