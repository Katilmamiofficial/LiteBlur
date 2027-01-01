#!/usr/bin/env python3
"""Render the GitHub Release body from the Markdown template."""

import os
import subprocess
from datetime import datetime, timezone
from pathlib import Path


def git(*args: str) -> str:
    try:
        return subprocess.check_output(
            ["git", *args], stderr=subprocess.DEVNULL, text=True
        ).strip()
    except Exception:
        return ""


def commit_bullets() -> str:
    previous = git("describe", "--tags", "--abbrev=0", "HEAD^")
    if previous:
        log = git(
            "log",
            f"{previous}..HEAD",
            "--no-merges",
            "--pretty=format:- %s (`%h`)",
        )
    else:
        log = git("log", "-8", "--no-merges", "--pretty=format:- %s (`%h`)")
    lines = [line for line in log.splitlines() if line.strip()]
    if not lines:
        return "- Maintenance build"
    return "\n".join(lines[:20])


def main() -> None:
    env = os.environ
    owner, repo = env.get("GITHUB_REPOSITORY", "/").split("/", 1)
    version = env["VERSION"]
    tag = env["TAG"]
    apk = env["APK"]
    signed = env.get("SIGNED", "false") == "true"

    template = Path(".github/release-notes.md.tmpl").read_text(encoding="utf-8")
    replacements = {
        "{{VERSION}}": version,
        "{{TAG}}": tag,
        "{{BUILD}}": env.get("GITHUB_RUN_NUMBER", ""),
        "{{DATE}}": datetime.now(timezone.utc).strftime("%Y-%m-%d"),
        "{{APK}}": apk,
        "{{APK_URL}}": f"https://github.com/{owner}/{repo}/releases/download/{tag}/{apk}",
        "{{APK_SIZE}}": env.get("APK_SIZE", ""),
        "{{APK_SHA256}}": env.get("APK_SHA256", ""),
        "{{SIGNED_NOTE}}": (
            "Release keystore · stable updates"
            if signed
            else "Debug keystore · testing only"
        ),
        "{{COMMITS}}": commit_bullets(),
        "{{SHORT_SHA}}": env.get("GITHUB_SHA", "")[:7],
        "{{OWNER}}": owner,
        "{{REPO_NAME}}": repo,
        # Screenshots are attached to the same release from docs/screenshots,
        # so they stay visible even while the repository is private.
        "{{SHOT_LIGHT}}": (
            f"https://github.com/{owner}/{repo}/releases/download/{tag}/settings-light.png"
        ),
        "{{SHOT_DARK}}": (
            f"https://github.com/{owner}/{repo}/releases/download/{tag}/settings-dark.png"
        ),
    }
    for token, value in replacements.items():
        template = template.replace(token, value)
    print(template)


if __name__ == "__main__":
    main()
