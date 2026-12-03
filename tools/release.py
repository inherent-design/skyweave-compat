#!/usr/bin/env python3
"""Publish identical tested binaries with the current tag's git-cliff release body."""
import argparse
import hashlib
import pathlib
import shutil
import subprocess

RUNNERS = ('ubuntu-24.04', 'windows-2025', 'macos-15-intel')

def release_notes(root):
    notes = subprocess.check_output([
        "git-cliff", "--config", str(root / "cliff.toml"),
        "--repository", str(root), "--offline", "--no-exec",
        "--current", "--strip", "all",
    ], cwd=root, text=True, encoding="utf-8")
    if not notes.strip():
        raise ValueError("git-cliff produced no notes for the release tag")
    path = root / "build/release-notes.md"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(notes, encoding="utf-8", newline="\n")
    return path


def main():
    root = pathlib.Path(__file__).resolve().parents[1]
    version = next(
        line.split("=", 1)[1]
        for line in (root / "gradle.properties").read_text().splitlines()
        if line.startswith("mod_version=")
    )
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag")
    parser.add_argument("--stage-only", action="store_true", help="Validate and stage without publishing")
    args = parser.parse_args()
    tag = args.tag
    if tag != f"v{version}":
        raise SystemExit("Tag must equal mod_version")
    head = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
    tag_head = subprocess.check_output(["git", "rev-parse", f"{tag}^{{commit}}"], cwd=root, text=True).strip()
    if head != tag_head:
        raise SystemExit("Release checkout does not match tag")

    notes = None if args.stage_only else release_notes(root)

    destination = root / "build/release"
    destination.mkdir(parents=True, exist_ok=False)
    for filename in [
        f"skyweave-compat-{version}-mc1.21.1-neoforge.jar",
        f"skyweave-compat-{version}-sources.jar",
    ]:
        builds = [
            root / "build/ci" / f"build-{runner}" / "libs" / filename
            for runner in RUNNERS
        ]
        hashes = {hashlib.sha256(path.read_bytes()).hexdigest() for path in builds}
        if len(hashes) != 1:
            raise SystemExit(f"Cross-platform build mismatch: {filename}")
        shutil.copyfile(builds[0], destination / filename)

    subprocess.run([
        "git", "archive", "--format=zip", f"--prefix=skyweave-compat-{version}/",
        f"--output={destination / f'skyweave-compat-{version}-source.zip'}", head,
    ], cwd=root, check=True)
    assets = sorted(destination.iterdir())
    for algorithm in ["sha256", "sha512"]:
        manifest = destination / f"{algorithm.upper()}SUMS"
        manifest.write_text("".join(
            f"{hashlib.new(algorithm, path.read_bytes()).hexdigest()}  {path.name}\n"
            for path in assets
        ), encoding="utf-8")
    if args.stage_only:
        print("Verified release files:", destination)
        raise SystemExit(0)
    subprocess.run([
        "gh", "release", "create", tag,
        *map(str, sorted(destination.iterdir())),
        "--verify-tag", "--draft", "--prerelease", "--title", f"Skyweave: Compatibility Patches {version}",
        "--notes-file", str(notes),
    ], cwd=root, check=True)
    subprocess.run(["gh", "release", "edit", tag, "--draft=false"], cwd=root, check=True)


if __name__ == "__main__":
    main()
