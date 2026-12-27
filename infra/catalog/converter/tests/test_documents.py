"""render, check and verify: no originals and no third-party packages."""

import hashlib
import json
import subprocess
import unittest

from description import CatalogTest

import documents  # noqa: E402  (description adds the converter to sys.path)


class DocumentsTest(CatalogTest):
    def locked(self, item, content="v1"):
        """Saves the description and a lock as if convert had produced files for the model."""
        self.catalog.save()
        path = self.catalog.root / "infra/catalog/files.lock.json"
        lock = self.catalog.lock if path.is_file() else {"images": {}, "models": {}}
        self.catalog.out.mkdir(exist_ok=True)
        entry = {"sourceSha256": "0" * 64, "rotateY": item.get("rotateY", 0),
                 "surface": item["surface"], "converterVersion": "1.0.0",
                 "dimensions": {"width": 1.0, "height": 1.0, "depth": 1.0}}
        for platform, extension in (("ios", "usdz"), ("android", "glb")):
            data = f"{item['key']} {platform} {content}".encode()
            digest = hashlib.sha256(data).hexdigest()
            (self.catalog.out / f"{digest}.{extension}").write_bytes(data)
            entry[platform] = {"sha256": digest, "sizeBytes": len(data)}
        lock["models"][item["id"]] = entry
        path.write_text(json.dumps(lock))

    def test_skeleton_converter_sourceInvalidListsEveryProblem(self):
        self.catalog.describe("wall-shelf", "wall", canHoldItems=True, category="nowhere")
        self.catalog.describe("link", preview="https://example.invalid/a.png")
        self.catalog.describe("extra", colour="red")
        self.catalog.data["tagTypes"][0]["isRoom"] = False
        self.catalog.save()
        result = self.run_cli("render")
        self.fails(result, "E_SOURCE_INVALID wall-shelf", "E_SOURCE_INVALID link",
                   "E_SOURCE_INVALID extra", "E_SOURCE_INVALID office")
        self.assertIn("nowhere", result[1])
        self.assertFalse((self.catalog.root / "backend").exists())

    def test_skeleton_converter_renderBuildsDocumentsOfPublishedModelsOnly(self):
        item = self.catalog.describe()
        self.catalog.describe("draft", published=False)
        self.locked(item)
        self.ok(self.run_cli("render"))
        (model,) = self.catalog.generated("catalog-models.json")["models"]
        self.assertEqual(model["id"], item["id"])
        assets = self.catalog.generated("assets.json")["assets"]
        for platform, extension in (("ios", "usdz"), ("android", "glb")):
            file = model["files"][platform]
            prefix, identifier = file["url"].rsplit("/", 1)
            self.assertEqual(prefix, "{{assetBaseUrl}}/api/v1/assets")
            self.assertEqual(identifier, documents.asset_id(
                f"model/{item['id']}/1/{platform}/{file['sha256']}"))
            self.assertEqual(assets[identifier]["file"], f"{file['sha256']}.{extension}")
        self.assertEqual(len(assets), 2)

    def test_skeleton_converter_assetIdMatchesTheSpecificationExample(self):
        name = "image/5975cf1bba432391c94667f5886225f69377c0aa8b9fa21fddfb21c89bcf9092"
        self.assertEqual(documents.asset_id(name), "825b2593-aa7b-56bf-89a6-f55d2895f4ae")

    def test_skeleton_converter_lockStaleAndGeneratedStale(self):
        item = self.catalog.describe()
        self.locked(item)
        self.ok(self.run_cli("render"))
        self.ok(self.run_cli("render", "--check"))
        item["name"] = "Renamed"
        self.catalog.save()
        self.fails(self.run_cli("render", "--check"), "E_GENERATED_STALE catalog-models.json")
        item["rotateY"] = 180
        self.catalog.save()
        self.fails(self.run_cli("render"), "E_LOCK_STALE thing")

    def test_skeleton_converter_versionAndRemovedIdAgainstBaseRef(self):
        item = self.catalog.describe(version=2)
        self.locked(item)

        def git(*args):
            subprocess.run(["git", "-C", str(self.catalog.root), "-c", "user.name=t",
                            "-c", "user.email=t@example.invalid", "-c", "commit.gpgsign=false",
                            *args], check=True, capture_output=True)

        git("init", "-q")
        git("add", ".")
        git("commit", "-qm", "base")
        self.ok(self.run_cli("check", "--base", "HEAD"))
        item["version"] = 1
        self.catalog.save()
        self.fails(self.run_cli("check", "--base", "HEAD"), "E_VERSION thing")
        item["version"] = 2
        self.locked(item, "changed file")
        self.fails(self.run_cli("check", "--base", "HEAD"), "E_VERSION thing")
        item["version"] = 3
        self.catalog.save()
        self.ok(self.run_cli("check", "--base", "HEAD"))
        self.catalog.data["models"] = []
        self.catalog.save()
        self.fails(self.run_cli("check", "--base", "HEAD"), "E_ID_REMOVED thing")
        self.assertEqual(self.run_cli("check", "--base", "no-such-ref")[0], 2)

    def test_skeleton_converter_assetInvalid(self):
        self.locked(self.catalog.describe())
        self.ok(self.run_cli("render"))
        self.ok(self.run_cli("verify", "--files", str(self.catalog.out)))
        files = sorted(self.catalog.out.iterdir())
        files[0].unlink()
        files[1].write_bytes(b"x" * files[1].stat().st_size)
        result = self.run_cli("verify", "--files", str(self.catalog.out))
        self.fails(result, f"E_ASSET_INVALID {files[0].name}", f"E_ASSET_INVALID {files[1].name}")


if __name__ == "__main__":
    unittest.main()
