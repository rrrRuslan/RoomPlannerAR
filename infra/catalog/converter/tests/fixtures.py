"""Small synthetic USDZ originals, created inside a temporary directory."""

import io
import os
from pathlib import Path

from PIL import Image
from pxr import Gf, Sdf, Usd, UsdGeom, UsdShade, UsdSkel, Vt

from description import Catalog

FACES = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]
FACE_NORMALS = [(-1, 0, 0), (1, 0, 0), (0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1)]


def box(low, high):
    return [(x, y, z) for x in (low[0], high[0]) for y in (low[1], high[1])
            for z in (low[2], high[2])]


def picture(size=(8, 8), color=(128, 128, 255), kind="PNG", noise=False):
    image = Image.frombytes("RGB", size, os.urandom(size[0] * size[1] * 3)) if noise \
        else Image.new("RGB", size, color)
    out = io.BytesIO()
    image.save(out, kind)
    return out.getvalue()


def material(stage, path, textures):
    """textures: input name -> (path inside the archive, output channel)."""
    result = UsdShade.Material.Define(stage, path)

    def shader(name, kind):
        node = UsdShade.Shader.Define(stage, f"{path}/{name}")
        node.CreateIdAttr(kind)
        return node

    surface = shader("surface", "UsdPreviewSurface")
    result.CreateSurfaceOutput().ConnectToSource(surface.ConnectableAPI(), "surface")
    reader = shader("reader", "UsdPrimvarReader_float2")
    reader.CreateInput("varname", Sdf.ValueTypeNames.Token).Set("st")
    st = reader.CreateOutput("result", Sdf.ValueTypeNames.Float2)
    for name, (file, channel) in textures.items():
        node = shader(f"{name}_texture", "UsdUVTexture")
        node.CreateInput("file", Sdf.ValueTypeNames.Asset).Set(Sdf.AssetPath(file))
        node.CreateInput("st", Sdf.ValueTypeNames.Float2).ConnectToSource(st)
        if name == "normal":
            node.CreateInput("scale", Sdf.ValueTypeNames.Float4).Set(Gf.Vec4f(2, 2, 2, 2))
            node.CreateInput("bias", Sdf.ValueTypeNames.Float4).Set(Gf.Vec4f(-1, -1, -1, -1))
        single = channel != "rgb"
        kind = Sdf.ValueTypeNames.Float if single else Sdf.ValueTypeNames.Float3
        surface_kind = {"diffuseColor": Sdf.ValueTypeNames.Color3f,
                        "normal": Sdf.ValueTypeNames.Normal3f}.get(name, kind)
        surface.CreateInput(name, surface_kind).ConnectToSource(node.CreateOutput(channel, kind))
    return result


def usdz(path, points=None, textures=None, files=None, materials=1, uvs=None, tweak=None,
         up="Y", unit=1.0, normals=True, uv=True):
    """A box (or the given 8 points) under /Root/Node/Mesh.

    textures: input -> (archive path, channel); files: archive path -> bytes;
    materials=2 splits the faces between two materials; tweak(stage, mesh, nodes) edits the result.
    """
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    work = path.parent / f".{path.stem}"
    work.mkdir()
    if textures is None:
        textures = {"diffuseColor": ("0/color.png", "rgb")}
        files = {"0/color.png": picture()}
    stage = Usd.Stage.CreateNew(str(work / "model.usdc"))
    UsdGeom.SetStageUpAxis(stage, up)
    UsdGeom.SetStageMetersPerUnit(stage, unit)
    root = UsdGeom.Xform.Define(stage, "/Root")
    stage.SetDefaultPrim(root.GetPrim())
    node = UsdGeom.Xform.Define(stage, "/Root/Node")
    mesh = UsdGeom.Mesh.Define(stage, "/Root/Node/Mesh")
    points = points or box((0, 0, 0), (1, 1, 1))
    mesh.CreatePointsAttr([Gf.Vec3f(*p) for p in points])
    mesh.CreateFaceVertexCountsAttr([4] * 6)
    mesh.CreateFaceVertexIndicesAttr([i for face in FACES for i in face])
    mesh.CreateSubdivisionSchemeAttr(UsdGeom.Tokens.none)
    api = UsdGeom.PrimvarsAPI(mesh.GetPrim())
    if normals:
        primvar = api.CreatePrimvar("normals", Sdf.ValueTypeNames.Normal3fArray, "faceVarying")
        primvar.Set([Gf.Vec3f(*n) for n in FACE_NORMALS])
        primvar.SetIndices(Vt.IntArray([i // 4 for i in range(24)]))
    if uv:
        primvar = api.CreatePrimvar("st", Sdf.ValueTypeNames.TexCoord2fArray, "vertex")
        primvar.Set([Gf.Vec2f(*v) for v in uvs or [(i / 8, i / 16) for i in range(8)]])
    binding = UsdShade.MaterialBindingAPI.Apply(mesh.GetPrim())
    first = material(stage, "/Root/First", textures)
    binding.Bind(first)
    if materials == 2:
        second = material(stage, "/Root/Second", {})
        for name, faces, target in (("a", [0, 1, 2], first), ("b", [3, 4, 5], second)):
            subset = binding.CreateMaterialBindSubset(name, Vt.IntArray(faces))
            UsdShade.MaterialBindingAPI.Apply(subset.GetPrim()).Bind(target)
    if tweak:
        tweak(stage, mesh, {"root": root, "node": node})
    stage.GetRootLayer().Save()
    writer = Sdf.ZipFileWriter.CreateNew(str(path))
    writer.AddFile(str(work / "model.usdc"), "model.usdc")
    for number, (name, data) in enumerate((files or {}).items()):
        (work / str(number)).write_bytes(data)
        writer.AddFile(str(work / str(number)), name)
    writer.Save()
    return path


class Originals(Catalog):
    """A description whose originals exist on disk."""

    def model(self, key="thing", surface="floor", original=None, **fields):
        item = self.describe(key, surface, **fields)
        usdz(self.originals / item["source"], **(original or {}))
        return item

    def image(self, path, data):
        (self.originals / path).parent.mkdir(parents=True, exist_ok=True)
        (self.originals / path).write_bytes(data)
        return path


def animate(stage, mesh, nodes):
    nodes["node"].AddTranslateOp().Set(Gf.Vec3d(1, 0, 0), 1.0)


def skeleton(stage, mesh, nodes):
    UsdSkel.Skeleton.Define(stage, "/Root/Skeleton")


def transparent(stage, mesh, nodes):
    surface = UsdShade.Shader(stage.GetPrimAtPath("/Root/First/surface"))
    surface.CreateInput("opacity", Sdf.ValueTypeNames.Float).Set(0.5)


def mirrored(stage, mesh, nodes):
    nodes["node"].AddScaleOp().Set(Gf.Vec3f(-1, 1, 1))


def external(stage, mesh, nodes):
    stage.OverridePrim("/Root/Other").GetReferences().AddReference("missing.usdc")


def other_shader(stage, mesh, nodes):
    UsdShade.Shader(stage.GetPrimAtPath("/Root/First/surface")).CreateIdAttr("ND_standard_surface")
