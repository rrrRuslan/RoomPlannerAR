"""convert, against synthetic originals."""

import io
import json
import shutil
import struct
import unittest
import zipfile
from pathlib import Path
from unittest import mock

import description
import fixtures
import mp4
from PIL import Image
from pxr import Usd, UsdGeom, UsdShade

import convert  # noqa: E402  (description adds the converter to sys.path)
import glb  # noqa: E402
import model  # noqa: E402
import video  # noqa: E402


class CatalogTest(description.CatalogTest):
    def setUp(self):
        super().setUp()
        self.catalog = fixtures.Originals(self.directory / "convert")

    def convert(self, *args):
        self.catalog.save()
        return self.run_cli("convert", "--originals", str(self.catalog.originals),
                            "--out", str(self.catalog.out), *args)

    def file(self, item, platform):
        entry = self.catalog.lock["models"][item["id"]][platform]
        extension = "usdz" if platform == "ios" else "glb"
        return self.catalog.out / f"{entry['sha256']}.{extension}"

    def glb_points(self, item):
        return glb.read_back(self.file(item, "android"))[0]

    def usdz_points(self, item):
        stage = Usd.Stage.Open(str(self.file(item, "ios")))
        cache = UsdGeom.XformCache()
        return [tuple(cache.GetLocalToWorldTransform(p).Transform(point))
                for p in stage.Traverse() if p.IsA(UsdGeom.Mesh)
                for point in UsdGeom.Mesh(p).GetPointsAttr().Get()]

    def assert_bounds(self, points, low, high):
        for axis in range(3):
            self.assertAlmostEqual(min(p[axis] for p in points), low[axis], delta=0.001)
            self.assertAlmostEqual(max(p[axis] for p in points), high[axis], delta=0.001)


class GeometryTest(CatalogTest):
    def test_skeleton_converter_nestedAndRootTransformsAreBakedAndPivotFollowsSurface(self):
        def transforms(stage, mesh, nodes):
            nodes["root"].AddTranslateOp().Set((5, -3, 2))
            nodes["root"].AddScaleOp().Set((2, 2, 2))
            nodes["node"].AddRotateXOp().Set(-90)
            nodes["node"].AddScaleOp().Set((0.005, 0.005, 0.005))

        # Local x, y, z end up as x, z, -y: 100 x 50 x 200 gives 1 x 2 x 0.5 m.
        original = {"points": fixtures.box((-20, 15, -50), (80, 65, 150)), "tweak": transforms}
        expected = {"floor": ((-0.5, 0, -0.25), (0.5, 2, 0.25)),
                    "wall": ((-0.5, -1, 0), (0.5, 1, 0.5)),
                    "ceiling": ((-0.5, -2, -0.25), (0.5, 0, 0.25))}
        items = {s: self.catalog.model(s, s, original) for s in expected}
        self.ok(self.convert())
        for surface, (low, high) in expected.items():
            with self.subTest(surface):
                self.assert_bounds(self.glb_points(items[surface]), low, high)
                self.assert_bounds(self.usdz_points(items[surface]), low, high)
                self.assertEqual(self.catalog.lock["models"][items[surface]["id"]]["dimensions"],
                                 {"width": 1.0, "height": 2.0, "depth": 0.5})

    def test_skeleton_converter_rotate90SwapsWidthAndDepthAndTurnsFrontToPlusX(self):
        points = fixtures.box((-0.5, 0, -0.25), (0.5, 1, 0.25))
        points[1] = (-0.5, 0, 0.75)  # the only vertex sticking out to the front, +Z
        item = self.catalog.model(original={"points": points}, rotateY=90)
        self.ok(self.convert())
        self.assertEqual(self.catalog.lock["models"][item["id"]]["dimensions"],
                         {"width": 1.0, "height": 1.0, "depth": 1.0})
        for found in (self.glb_points(item), self.usdz_points(item)):
            front = max(found, key=lambda p: p[0])
            self.assertEqual([round(v, 3) for v in front], [0.5, 0.0, 0.5])
            self.assertEqual(sum(p[0] > 0.26 for p in set(map(tuple, found))), 1)

    def test_skeleton_converter_asymmetricMeshHasTheSameVerticesInBothFiles(self):
        points = fixtures.box((0, 0, 0), (1, 2, 3))
        points[7] = (1.5, 2.5, 3.25)
        item = self.catalog.model(original={"points": points})
        self.ok(self.convert())

        def rounded(found):
            return {tuple(round(v, 3) for v in p) for p in found}

        expected = rounded((x - 0.75, y, z - 1.625) for x, y, z in points)
        self.assertEqual(rounded(self.glb_points(item)), expected)
        self.assertEqual(rounded(self.usdz_points(item)), expected)


class MaterialTest(CatalogTest):
    def test_skeleton_converter_metallicGoesToBlueRoughnessToGreenAndVIsFlipped(self):
        textures = {"roughness": ("0/r.png", "r"), "metallic": ("0/m.png", "r")}
        files = {"0/r.png": fixtures.picture((8, 8), (64, 64, 64)),
                 "0/m.png": fixtures.picture((4, 4), (200, 200, 200))}
        uvs = [(0.0, 0.25)] + [(1.0, 1.0)] * 7
        item = self.catalog.model(original={"textures": textures, "files": files, "uvs": uvs})
        self.ok(self.convert())
        gltf, binary = glb.parse(self.file(item, "android"))
        index = gltf["materials"][0]["pbrMetallicRoughness"]["metallicRoughnessTexture"]["index"]
        view = gltf["bufferViews"][gltf["images"][gltf["textures"][index]["source"]]["bufferView"]]
        data = binary[view["byteOffset"]:view["byteOffset"] + view["byteLength"]]
        with Image.open(io.BytesIO(data)) as image:
            self.assertEqual(image.size, (8, 8))
            _, green, blue = image.convert("RGB").getpixel((4, 4))
        self.assertAlmostEqual(green, 64, delta=3)
        self.assertAlmostEqual(blue, 200, delta=3)
        attributes = gltf["meshes"][0]["primitives"][0]["attributes"]
        positions = glb.rows(gltf, binary, attributes["POSITION"])
        coordinates = glb.rows(gltf, binary, attributes["TEXCOORD_0"])
        first = {uv for p, uv in zip(positions, coordinates) if p == (-0.5, 0.0, -0.5)}
        self.assertEqual(first, {(0.0, 0.75)})

    def test_skeleton_converter_twoMaterialsStaySeparate(self):
        item = self.catalog.model(original={"materials": 2})
        self.ok(self.convert())
        gltf, _ = glb.parse(self.file(item, "android"))
        self.assertEqual(len(gltf["materials"]), 2)
        self.assertEqual(len(gltf["meshes"][0]["primitives"]), 2)
        stage = Usd.Stage.Open(str(self.file(item, "ios")))
        mesh = next(p for p in stage.Traverse() if p.IsA(UsdGeom.Mesh))
        bound = {str(UsdShade.MaterialBindingAPI(s.GetPrim()).ComputeBoundMaterial()[0].GetPath())
                 for s in UsdShade.MaterialBindingAPI(mesh).GetMaterialBindSubsets()}
        self.assertEqual(len(bound), 2)

    def test_skeleton_converter_textureTypeComesFromContentNamesAreAsciiAndBigOnesShrink(self):
        small = fixtures.picture((16, 16), kind="JPEG")
        textures = {"diffuseColor": ("0/колір.png", "rgb"), "normal": ("0/big.png", "rgb")}
        files = {"0/колір.png": small, "0/big.png": fixtures.picture((4096, 1024))}
        item = self.catalog.model(original={"textures": textures, "files": files})
        self.ok(self.convert())
        with zipfile.ZipFile(self.file(item, "ios")) as archive:
            names = archive.namelist()
            self.assertEqual(names[0], "model.usdc")
            self.assertTrue(all(name.isascii() for name in names), names)
            color = next(n for n in names if n.endswith(".jpg"))
            self.assertEqual(archive.read(color), small)  # untouched textures are not re-encoded
            big = next(n for n in names if n.startswith("textures/big"))
            with Image.open(io.BytesIO(archive.read(big))) as image:
                self.assertEqual(image.size, (2048, 512))
        gltf, _ = glb.parse(self.file(item, "android"))
        self.assertEqual(sorted(i["mimeType"] for i in gltf["images"]), ["image/jpeg", "image/png"])


class ErrorCodeTest(CatalogTest):
    def assert_nothing_written(self):
        self.assertFalse((self.catalog.root / "infra/catalog/files.lock.json").exists())
        self.assertEqual(list(self.catalog.out.glob("*")) if self.catalog.out.exists() else [], [])

    def test_skeleton_converter_sourceMissing(self):
        item = self.catalog.model()
        (self.catalog.originals / item["source"]).unlink()
        self.fails(self.convert(), "E_SOURCE_MISSING")

    def test_skeleton_converter_unsupportedModels(self):
        cases = {"animation": {"tweak": fixtures.animate},
                 "skeleton": {"tweak": fixtures.skeleton},
                 "transparency": {"tweak": fixtures.transparent},
                 "mirror": {"tweak": fixtures.mirrored},
                 "external": {"tweak": fixtures.external},
                 "shader": {"tweak": fixtures.other_shader},
                 "no-normals": {"normals": False},
                 "no-uv": {"uv": False},
                 "z-up": {"up": "Z"},
                 "centimetres": {"unit": 0.01}}
        for name, original in cases.items():
            self.catalog.model(name, original=original)
        self.catalog.model("fine")
        result = self.convert()
        self.fails(result, *(f"E_MODEL_UNSUPPORTED {name}:" for name in cases))
        self.assertNotIn(" fine:", result[1])
        self.assert_nothing_written()  # the good model is not stored either

    def test_skeleton_converter_modelSize(self):
        self.catalog.model("huge", original={"points": fixtures.box((0, 0, 0), (21, 1, 1))})
        self.catalog.model("flat", original={"points": fixtures.box((0, 0, 0), (1, 0, 1))})
        self.fails(self.convert(), "E_MODEL_SIZE huge", "E_MODEL_SIZE flat")

    def convert_with_broken_glb(self, item, damage):
        write = glb.write

        def broken(model, target):
            write(model, target)
            gltf, binary = glb.parse(target)
            damage(gltf)
            text = json.dumps(gltf).encode()
            text += b" " * (-len(text) % 4)
            Path(target).write_bytes(
                struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(binary))
                + struct.pack("<I4s", len(text), b"JSON") + text
                + struct.pack("<I4s", len(binary), b"BIN\0") + binary)

        with mock.patch.object(glb, "write", broken):
            entry, errors = convert.convert_model(
                item, self.catalog.originals / item["source"], self.directory)
        self.assertIsNone(entry)
        return "\n".join(errors)

    def test_skeleton_converter_outputInvalidWhenTheWrittenFilesBreakTheRules(self):
        item = self.catalog.model()
        moved = self.convert_with_broken_glb(
            item, lambda gltf: gltf["nodes"][0].update(translation=[1, 0, 0]))
        self.assertIn("E_OUTPUT_INVALID thing: GLB: трансформація", moved)
        invalid = self.convert_with_broken_glb(
            item, lambda gltf: gltf["accessors"][0].update(max=[9, 9, 9]))
        self.assertIn("E_OUTPUT_INVALID thing: glTF-Validator: ACCESSOR_MAX_MISMATCH", invalid)
        with mock.patch.object(model, "write_usdz", lambda m, target, work: shutil.copy(
                self.catalog.originals / item["source"], target)):
            _, errors = convert.convert_model(
                item, self.catalog.originals / item["source"], self.directory)
        # The original itself: not at the pivot, and its `varname` fails UsdValidation.
        self.assertIn("E_OUTPUT_INVALID thing: USDZ: точка опори не в нулі", errors)
        self.assertTrue(any("USDZ: UsdValidation: " in e for e in errors), errors)

    def test_skeleton_converter_fileTooLarge(self):
        noise = fixtures.picture((2048, 2048), noise=True)
        textures = {"diffuseColor": ("0/a.png", "rgb"), "normal": ("0/b.png", "rgb")}
        files = {"0/a.png": noise, "0/b.png": fixtures.picture((2048, 2048), noise=True)}
        preview = self.catalog.image("Images/big.png", fixtures.picture((512, 512), noise=True))
        self.catalog.model(original={"textures": textures, "files": files}, preview=preview)
        self.fails(self.convert(), "E_FILE_TOO_LARGE thing", "E_FILE_TOO_LARGE Images/big.png")
        self.assert_nothing_written()


class GuideTest(CatalogTest):
    def topic(self, key, data=None, **fields):
        item = self.catalog.topic(key, video=f"Guide videos/Task {key}_.mp4", **fields)
        if data != b"":
            self.catalog.image(item["video"], data or mp4.mp4()[0])
        return item

    def test_skeleton_converter_guideVideosAndIconsAreConvertedOnce(self):
        self.catalog.model()
        icon = self.catalog.image("Icons/a.png", fixtures.picture((200, 200)))
        topic = self.topic("one", icon=icon)
        self.topic("draft", b"", published=False)  # no original needed
        self.assertIn("converted: 3", self.ok(self.convert()))
        entry = self.catalog.lock["videos"][topic["video"]]
        file = self.catalog.out / f"{entry['file']['sha256']}.mp4"
        self.assertEqual(file.read_bytes(), video.prepare(mp4.mp4()[0]))
        self.assertEqual(list(self.catalog.lock["videos"]), [topic["video"]])
        image = self.catalog.lock["images"][icon]["file"]
        with Image.open(self.catalog.out / f"{image['sha256']}.png") as found:
            self.assertEqual(found.size, (128, 128))
        lock = (self.catalog.root / "infra/catalog/files.lock.json").read_bytes()
        self.assertIn("converted: 0", self.ok(self.convert()))
        self.assertIn("converted: 1", self.ok(self.convert("--only", "thing", "--force")))
        self.assertEqual((self.catalog.root / "infra/catalog/files.lock.json").read_bytes(), lock)
        self.ok(self.run_cli("render"))
        self.ok(self.run_cli("verify", "--files", str(self.catalog.out)))

    def test_skeleton_converter_guideVideoErrorsLeaveTheLockAlone(self):
        self.topic("missing", b"")
        self.fails(self.convert(), "E_SOURCE_MISSING")
        self.catalog.topics = None
        (self.catalog.root / "infra/catalog/source/guide.json").unlink()
        self.topic("hevc", mp4.mp4(video=mp4.video_entry(b"hvc1"))[0])
        self.topic("huge", mp4.mp4()[0] + mp4.box(b"free", bytes(20 * 1024 * 1024)))
        self.topic("fine", mp4.mp4(media=b"wxyz")[0])
        result = self.convert()
        self.fails(result, "E_VIDEO_UNSUPPORTED Guide videos/Task hevc_.mp4: кодек hvc1",
                   "E_FILE_TOO_LARGE Guide videos/Task huge_.mp4")
        self.assertFalse((self.catalog.root / "infra/catalog/files.lock.json").exists())
        self.assertEqual(list(self.catalog.out.glob("*")), [])
        self.catalog.topics = [self.catalog.topics[-1]]
        with mock.patch.object(video, "faststart", lambda data: data):
            self.fails(self.convert(), "E_OUTPUT_INVALID Guide videos/Task fine_.mp4")


class CommandTest(CatalogTest):
    def test_skeleton_converter_secondConvertChangesNothing(self):
        preview = self.catalog.image("Images/p.png", fixtures.picture((1000, 500)))
        item = self.catalog.model(preview=preview)
        self.assertIn("converted: 2", self.ok(self.convert()))
        lock = self.catalog.root / "infra/catalog/files.lock.json"
        before = (lock.stat().st_mtime_ns, lock.read_bytes(), sorted(self.catalog.out.iterdir()))
        self.assertIn("converted: 0", self.ok(self.convert()))
        after = (lock.stat().st_mtime_ns, lock.read_bytes(), sorted(self.catalog.out.iterdir()))
        self.assertEqual(before, after)
        # --force repeats the work. The USDZ bytes are not compared: USD's .usdc writer
        # occasionally lays out the same content differently.
        first = self.catalog.lock
        self.assertIn("converted: 2", self.ok(self.convert("--force")))
        self.assertEqual(self.catalog.lock["images"], first["images"])
        self.assertEqual(self.catalog.lock["models"][item["id"]]["android"],
                         first["models"][item["id"]]["android"])
        image = self.catalog.lock["images"][preview]["file"]
        with Image.open(self.catalog.out / f"{image['sha256']}.png") as resized:
            self.assertEqual(resized.size, (512, 256))
        self.assertIn(item["id"], self.catalog.lock["models"])
        self.ok(self.run_cli("render"))
        self.ok(self.run_cli("verify", "--files", str(self.catalog.out)))

    def test_skeleton_converter_wrongArgumentsExitWith2(self):
        self.catalog.model()
        self.catalog.save()
        inside = self.directory / "clone"
        (inside / ".git").mkdir(parents=True)
        code, output = self.run_cli("convert", "--originals", str(self.catalog.originals),
                                    "--out", str(inside / "files"))
        self.assertEqual(code, 2, output)
        self.assertFalse((inside / "files").exists())
        self.assertEqual(self.convert("--only", "no-such-key")[0], 2)
        with mock.patch.object(shutil, "which", return_value=None):
            self.assertEqual(self.convert()[0], 2)


if __name__ == "__main__":
    unittest.main()
