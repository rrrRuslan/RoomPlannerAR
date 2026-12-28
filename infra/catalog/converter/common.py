"""Errors, hashing, paths and JSON shared by all commands."""

import hashlib
import json
from pathlib import Path


class Errors(list):
    """Lines '<code> <key or path>: <text>'; a command reports all of them at once."""

    def add(self, code, where, text):
        self.append(f"{code} {where}: {text}")


class UsageError(Exception):
    """Wrong arguments or a required program is missing: exit code 2."""


class Layout:
    """Where the converter reads and writes inside the repository."""

    def __init__(self, root):
        root = Path(root)
        self.root = root
        self.source = root / "infra/catalog/source"
        self.lock = root / "infra/catalog/files.lock.json"
        self.generated = root / "backend/src/main/resources/catalog"


def sha256_file(path):
    with open(path, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def dump_json(data, sort_keys=False):
    return json.dumps(data, ensure_ascii=False, indent=2, sort_keys=sort_keys) + "\n"


def read_lock(layout):
    if not layout.lock.is_file():
        return {"images": {}, "models": {}, "videos": {}}
    # A lock written before the guide appeared has no `videos`.
    return {"videos": {}, **json.loads(layout.lock.read_text("utf-8"))}
