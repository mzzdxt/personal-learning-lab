import argparse
from pathlib import Path
import subprocess


TAG = "android-16.0.0_r1"
FILE = Path("core/java/android/app/ActivityThread.java")
METHOD = "public void handleResumeActivity(ActivityClientRecord r, boolean finalStateRequest,"
ANCHOR = "        final Activity a = r.activity;\n"
MARKER = """        if (Build.IS_DEBUGGABLE
                && "dev.learninglab.framework".equals(a.getPackageName())) {
            Slog.i("LearningLabResume", "resumed_before_window");
        }
"""


def git(path, *args):
    return subprocess.check_output(["git", "-C", str(path), *args], text=True).strip()


def mark(source):
    start = source.index(METHOD)
    window = source.index("wm.addView(decor, l);", start)
    if source.count(METHOD) != 1 or source.count(ANCHOR, start, window) != 1:
        raise ValueError("Unexpected handleResumeActivity structure")
    if "resumed_before_window" in source:
        raise ValueError("The learning marker is already present")
    target = source.index(ANCHOR, start, window) + len(ANCHOR)
    return source[:target] + MARKER + source[target:]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("aosp_root", type=Path)
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    base = args.aosp_root.resolve() / "frameworks/base"
    if git(base, "rev-parse", "HEAD") != git(base, "rev-parse", f"{TAG}^{{commit}}"):
        parser.error(f"Expected frameworks/base at {TAG}")
    if git(base, "status", "--porcelain", "--", str(FILE)):
        parser.error(f"{FILE} already has local changes")
    path = base / FILE
    changed = mark(path.read_text())
    if args.apply:
        path.write_text(changed)
    print(f"{TAG} activity resume marker {'applied' if args.apply else 'anchor verified'}")


if __name__ == "__main__":
    main()
