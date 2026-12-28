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

    def locked_videos(self, *topics):
        """Adds entries for videos (and icons) of the topics to an existing lock."""
        self.catalog.save()
        path = self.catalog.root / "infra/catalog/files.lock.json"
        lock = self.catalog.lock
        lock.setdefault("videos", {})
        for topic in topics:
            digest = hashlib.sha256(topic["video"].encode()).hexdigest()
            lock["videos"][topic["video"]] = {"sourceSha256": "0" * 64, "file": {
                "sha256": digest, "sizeBytes": 1, "contentType": "video/mp4"}}
            if "icon" in topic:
                lock["images"][topic["icon"]] = {"sourceSha256": "0" * 64, "file": {
                    "sha256": "1" * 64, "sizeBytes": 1, "contentType": "image/png"}}
        path.write_text(json.dumps(lock))

    def test_skeleton_converter_guidePositionsCountPublishedTopicsOfEachSection(self):
        self.locked(self.catalog.describe())
        first = self.catalog.topic("first", icon="Icons/a.png")
        scan = self.catalog.topic("scan", "scans", platforms=["ios"])
        self.catalog.topic("draft", published=False)
        second = self.catalog.topic("second", platforms=["android"])
        self.locked_videos(first, scan, second)
        self.ok(self.run_cli("render"))
        self.ok(self.run_cli("render", "--check"))
        topics = self.catalog.generated("guide.json")["topics"]
        self.assertEqual([(t["id"], t["position"]) for t in topics],
                         [(first["id"], 0), (scan["id"], 0), (second["id"], 1)])
        self.assertEqual(topics[1]["platforms"], ["ios"])
        self.assertNotIn("platforms", topics[0])
        self.assertNotIn("iconUrl", topics[1])
        assets = self.catalog.generated("assets.json")["assets"]
        for url, name, extension in ((topics[0]["videoUrl"], "video", "mp4"),
                                     (topics[0]["iconUrl"], "image", "png")):
            identifier = url.rsplit("/", 1)[1]
            digest = assets[identifier]["sha256"]
            self.assertEqual(identifier, documents.asset_id(f"{name}/{digest}"))
            self.assertEqual(assets[identifier]["file"], f"{digest}.{extension}")
        first["title"] = "Renamed"
        self.catalog.save()
        self.fails(self.run_cli("render", "--check"), "E_GENERATED_STALE guide.json")
        self.catalog.topic("unconverted")
        self.catalog.save()
        self.fails(self.run_cli("render"), "E_LOCK_STALE Videos/unconverted.mp4")

    def test_skeleton_converter_withoutGuideAndLockVideosTheCatalogDoesNotChange(self):
        self.locked(self.catalog.describe())  # the lock has no `videos`
        self.ok(self.run_cli("render"))
        generated = self.catalog.root / "backend/src/main/resources/catalog"
        before = {p.name: p.read_bytes() for p in generated.iterdir()}
        self.assertEqual(sorted(before), ["assets.json", "catalog-menu.json",
                                          "catalog-models.json", "catalog-tags.json"])
        self.ok(self.run_cli("render", "--check"))
        topic = self.catalog.topic()
        self.locked_videos(topic)
        self.ok(self.run_cli("render"))
        for name in ("catalog-menu.json", "catalog-models.json", "catalog-tags.json"):
            self.assertEqual((generated / name).read_bytes(), before[name])

    def test_skeleton_converter_introTopicHasNoPlatforms(self):
        hidden = self.catalog.topic("hidden", published=False)
        self.catalog.topic("scan", "scans", platforms=["ios"])
        self.catalog.topic("next", platforms=["ios"])  # the intro once "hidden" is unpublished
        self.catalog.save()
        self.fails(self.run_cli("render"), "E_SOURCE_INVALID next")
        hidden["published"] = True
        self.catalog.save()
        self.assertNotIn("E_SOURCE_INVALID", self.run_cli("render")[1])

    def test_skeleton_converter_guideSourceRules(self):
        self.catalog.topic("long", title="x" * 121)
        self.catalog.topic("section", "other")
        self.catalog.topic("both", platforms=["ios", "android"])
        self.catalog.topic("url", video="https://example.invalid/a.mp4")
        self.catalog.topic("extra", position=1)
        self.catalog.save()
        self.fails(self.run_cli("render"), *(f"E_SOURCE_INVALID {key}" for key in
                                             ("long", "section", "both", "url", "extra")))

    def test_skeleton_converter_assetIdMatchesTheSpecificationExample(self):
        name = "image/5975cf1bba432391c94667f5886225f69377c0aa8b9fa21fddfb21c89bcf9092"
        self.assertEqual(documents.asset_id(name), "825b2593-aa7b-56bf-89a6-f55d2895f4ae")
        name = "video/0cab1c9617404faf2b24e221e189ca5945813e14d3f766345b09ca13bbe28ffc"
        self.assertEqual(documents.asset_id(name), "8427ab1e-7fe5-52c1-bf86-9eb8453eadb1")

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
        topic = self.catalog.topic()
        self.catalog.save()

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
        self.catalog.topics = []
        self.catalog.save()
        self.fails(self.run_cli("check", "--base", "HEAD"), f"E_ID_REMOVED {topic['key']}")
        (self.catalog.root / "infra/catalog/source/guide.json").unlink()
        self.catalog.topics = None
        self.fails(self.run_cli("check", "--base", "HEAD"), "E_ID_REMOVED intro")
        self.catalog.topics = [topic]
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
