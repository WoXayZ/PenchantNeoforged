#!/usr/bin/env python3
"""Upload the built Penchant jar to CurseForge project 1602528."""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

PROJECT_ID = "1602528"
UPLOAD_URLS = (
    "https://minecraft.curseforge.com/api/projects/{project_id}/upload-file",
    "https://legacy.curseforge.com/api/projects/{project_id}/upload-file",
)
PLACEHOLDER = "Replace this file with the CurseForge changelog"


def read_properties(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def changelog_text(path: Path) -> str:
    if not path.is_file():
        raise SystemExit("changelog.md is missing.")
    text = path.read_text(encoding="utf-8")
    if PLACEHOLDER in text:
        raise SystemExit("changelog.md is still the placeholder. Write the CurseForge notes for this release first.")
    cleaned = re.sub(r"<!--.*?-->", "", text, flags=re.S).strip()
    if not cleaned:
        raise SystemExit("changelog.md is empty.")
    return cleaned


def jar_path(root: Path, minecraft_version: str, mod_version: str) -> Path:
    prefix = "penchant-forge" if minecraft_version == "1.20.1" else "penchant-neoforge"
    path = root / "build" / "libs" / f"{prefix}-{mod_version}.jar"
    if not path.is_file():
        raise SystemExit(f"Release jar is missing: {path}")
    return path


def metadata(minecraft_version: str, changelog: str) -> dict:
    game_version = "26.2" if minecraft_version == "26.2.0" else minecraft_version
    loader = "Forge" if minecraft_version == "1.20.1" else "NeoForge"
    return {
        "changelog": changelog,
        "changelogType": "markdown",
        "releaseType": "release",
        "gameVersionNames": [game_version, loader, "Client", "Server"],
        "relations": {
            "projects": [
                {"slug": "patchouli", "type": "requiredDependency"},
            ]
        },
    }


def encode_multipart(fields: dict[str, str], file_field: str, file_path: Path) -> tuple[bytes, str]:
    boundary = "----PenchantCurseForgeBoundary"
    chunks: list[bytes] = []
    for name, value in fields.items():
        chunks.append(f"--{boundary}\r\n".encode())
        chunks.append(f'Content-Disposition: form-data; name="{name}"\r\n'.encode())
        chunks.append(b"Content-Type: application/json\r\n\r\n")
        chunks.append(value.encode("utf-8"))
        chunks.append(b"\r\n")
    chunks.append(f"--{boundary}\r\n".encode())
    chunks.append(
        f'Content-Disposition: form-data; name="{file_field}"; filename="{file_path.name}"\r\n'.encode()
    )
    chunks.append(b"Content-Type: application/java-archive\r\n\r\n")
    chunks.append(file_path.read_bytes())
    chunks.append(b"\r\n")
    chunks.append(f"--{boundary}--\r\n".encode())
    return b"".join(chunks), boundary


def upload(token: str, jar: Path, payload: dict) -> int:
    body, boundary = encode_multipart({"metadata": json.dumps(payload)}, "file", jar)
    last_error = "CurseForge upload failed."
    for template in UPLOAD_URLS:
        url = template.format(project_id=PROJECT_ID)
        request = urllib.request.Request(
            url,
            data=body,
            method="POST",
            headers={
                "X-Api-Token": token,
                "Content-Type": f"multipart/form-data; boundary={boundary}",
                "User-Agent": "PenchantReforgedRelease/1.0",
            },
        )
        try:
            with urllib.request.urlopen(request) as response:
                raw = response.read().decode("utf-8")
        except urllib.error.HTTPError as error:
            raw = error.read().decode("utf-8", errors="replace")
            last_error = f"{url} returned HTTP {error.code}: {raw}"
            continue
        except urllib.error.URLError as error:
            last_error = f"{url} could not be reached: {error}"
            continue
        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError:
            last_error = f"{url} returned a non-JSON response: {raw}"
            continue
        file_id = parsed.get("id")
        if isinstance(file_id, int):
            print(f"Uploaded {jar.name} to CurseForge as file {file_id}.")
            return file_id
        last_error = f"{url} returned an unexpected response: {raw}"
    raise SystemExit(last_error)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    root = Path(__file__).resolve().parent.parent
    props = read_properties(root / "gradle.properties")
    minecraft_version = props["minecraft_version"]
    mod_version = props["mod_version"]
    changelog = changelog_text(root / "changelog.md")
    payload = metadata(minecraft_version, changelog)

    if args.dry_run:
        print(json.dumps({"mod_version": mod_version, "metadata": payload}, indent=2))
        return

    token = os.environ.get("CURSEFORGE_TOKEN", "").strip()
    if not token:
        raise SystemExit("CURSEFORGE_TOKEN is missing.")

    upload(token, jar_path(root, minecraft_version, mod_version), payload)


if __name__ == "__main__":
    try:
        main()
    except KeyError as error:
        raise SystemExit(f"gradle.properties is missing {error}.") from error
