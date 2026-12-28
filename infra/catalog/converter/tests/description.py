"""A temporary repository root with a catalog description; needs only the standard library."""

import contextlib
import io
import json
import sys
import tempfile
import unittest
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import cli  # noqa: E402


def new_id():
    return str(uuid.uuid4())


class Catalog:
    """Description files of a temporary repository root and the originals they point to."""

    def __init__(self, directory):
        self.root = Path(directory) / "repo"
        self.originals = Path(directory) / "originals"
        self.out = Path(directory) / "out"
        self.originals.mkdir(parents=True)
        self.data = {
            "rooms": [{"id": new_id(), "key": "office", "name": "Office", "active": True,
                       "tag": "office", "categories": ["things"]}],
            "categories": [{"id": new_id(), "key": "things", "name": "Things", "active": True}],
            "tagTypes": [{"id": new_id(), "key": "room", "name": "Room", "isRoom": True}],
            "tags": [{"id": new_id(), "key": "office", "type": "room", "name": "office"}],
            "models": [],
        }
        self.topics = None  # guide.json is written only when a test adds a topic

    def describe(self, key="thing", surface="floor", **fields):
        item = {"id": new_id(), "key": key, "name": key, "published": True, "version": 1,
                "category": "things", "tags": ["office"], "surface": surface,
                "canHoldItems": False, "canBePlacedOnItem": False,
                "source": f"Models/{key}.usdz", **fields}
        self.data["models"].append(item)
        return item

    def topic(self, key="intro", section="designs", **fields):
        item = {"id": new_id(), "key": key, "title": key, "section": section, "published": True,
                "video": f"Videos/{key}.mp4", **fields}
        self.topics = [*(self.topics or []), item]
        return item

    def save(self):
        directory = self.root / "infra/catalog/source"
        directory.mkdir(parents=True, exist_ok=True)
        for name, lists in (("menu", ["rooms", "categories"]), ("tags", ["tagTypes", "tags"]),
                            ("models", ["models"])):
            text = json.dumps({key: self.data[key] for key in lists})
            (directory / f"{name}.json").write_text(text, "utf-8")
        if self.topics is not None:
            (directory / "guide.json").write_text(json.dumps({"topics": self.topics}), "utf-8")

    @property
    def lock(self):
        return json.loads((self.root / "infra/catalog/files.lock.json").read_text())

    def generated(self, name):
        path = self.root / "backend/src/main/resources/catalog" / name
        return json.loads(path.read_text("utf-8"))


class CatalogTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.directory = Path(temporary.name)
        self.catalog = Catalog(self.directory)

    def run_cli(self, *args):
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            code = cli.main(["--root", str(self.catalog.root), *args])
        return code, output.getvalue()

    def ok(self, result):
        self.assertEqual(result[0], 0, result[1])
        return result[1]

    def fails(self, result, *codes):
        self.assertEqual(result[0], 1, result[1])
        for code in codes:
            self.assertIn(code, result[1])
