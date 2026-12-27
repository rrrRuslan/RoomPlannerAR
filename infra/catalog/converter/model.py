"""Reads an original USDZ, moves its geometry to the pivot and writes the normalized USDZ."""

import io
import math
import os
import struct
import time
import zipfile
from dataclasses import dataclass, field
from pathlib import Path

from PIL import Image
from pxr import Gf, Sdf, Usd, UsdGeom, UsdShade, UsdUtils, UsdValidation, Vt

MAX_TEXTURE_SIDE = 2048
MAX_DIMENSION = 20.0
TEXTURED_INPUTS = ("diffuseColor", "normal", "roughness", "metallic", "occlusion", "emissiveColor")
# Fixed modification time of zip entries, so that the same input gives the same bytes.
ZIP_TIME = time.mktime((1980, 1, 1, 12, 0, 0, 0, 0, -1))


class ModelError(Exception):
    def __init__(self, code, problems):
        super().__init__("; ".join(problems))
        self.code, self.problems = code, problems


@dataclass
class Texture:
    data: bytes
    channel: str
    scale: tuple
    wrap: tuple
    uv: str


@dataclass
class Primvar:
    values: list
    interpolation: str
    indices: list

    def index(self, corner, face, point):
        i = {"constant": 0, "uniform": face, "faceVarying": corner}.get(self.interpolation, point)
        return self.indices[i] if self.indices else i


@dataclass
class Mesh:
    name: str
    points: list
    counts: list
    indices: list
    normals: Primvar
    uv: Primvar
    material: int
    subsets: list  # (name, face indices, material index)
    double_sided: bool
    left_handed: bool


@dataclass
class Material:
    path: Sdf.Path
    inputs: dict = field(default_factory=dict)  # input name -> Texture or constant


@dataclass
class Model:
    layer: Sdf.Layer
    meshes: list
    materials: list
    uv_name: str
    dimensions: tuple


def image_format(data):
    """'jpg' or 'png' by content, None for anything else; the extension is not trusted."""
    try:
        with Image.open(io.BytesIO(data)) as image:
            return {"JPEG": "jpg", "PNG": "png"}.get(image.format)
    except OSError:
        return None


def _zip_entries(path):
    with zipfile.ZipFile(path) as z:
        entries = {}
        for info in z.infolist():
            name = info.filename
            if not info.flag_bits & 0x800:  # USD writes UTF-8 names without the zip flag
                name = name.encode("cp437").decode("utf-8", "replace")
            entries[name] = z.read(info)
        return entries


def _value(shade_input, default=None):
    """(output name, shader) of a connected input, otherwise (None, constant value)."""
    attrs = shade_input.GetValueProducingAttributes() if shade_input else []
    if not attrs:
        return None, default
    attr = attrs[0]
    if UsdShade.Output.IsOutput(attr):
        return UsdShade.Output(attr).GetBaseName(), UsdShade.Shader(attr.GetPrim())
    value = attr.Get()
    return None, default if value is None else value


def _texture(shader, channel, name, package, entries, problems):
    if shader.GetIdAttr().Get() != "UsdUVTexture":
        problems.append(f"{name}: джерело {shader.GetIdAttr().Get()} не підтримується")
        return None
    asset = _value(shader.GetInput("file"))[1]
    resolved = asset.resolvedPath if asset else ""
    data = entries.get(resolved.removeprefix(package + "[").removesuffix("]"))
    if not resolved.startswith(package + "[") or data is None or not image_format(data):
        problems.append(f"{name}: текстура не є PNG чи JPEG усередині архіву")
        return None
    reader = _value(shader.GetInput("st"))[1]
    if not isinstance(reader, UsdShade.Shader) \
            or reader.GetIdAttr().Get() != "UsdPrimvarReader_float2":
        problems.append(f"{name}: розгортка має читатися напряму з primvar")
        return None
    scale = tuple(_value(shader.GetInput("scale"), (1, 1, 1, 1))[1])
    bias = tuple(_value(shader.GetInput("bias"), (0, 0, 0, 0))[1])
    expected = ((2, 2, 2), (-1, -1, -1)) if name == "normal" else ((1, 1, 1), (0, 0, 0))
    # glTF can express a scale of the base colour only (baseColorFactor).
    if bias[:3] != expected[1] or (name != "diffuseColor" and scale[:3] != expected[0]):
        problems.append(f"{name}: scale/bias текстури не підтримуються")
    wrap = tuple(str(_value(shader.GetInput(w), "useMetadata")[1]) for w in ("wrapS", "wrapT"))
    if "black" in wrap:
        problems.append(f"{name}: wrap black не підтримується")
    return Texture(data, channel, scale, wrap, str(_value(reader.GetInput("varname"), "st")[1]))


def _material(material, package, entries, problems):
    result = Material(material.GetPath())
    shader = material.ComputeSurfaceSource()[0]
    if not shader or shader.GetIdAttr().Get() != "UsdPreviewSurface":
        problems.append(f"матеріал {material.GetPath().name} не UsdPreviewSurface")
        return result
    for shade_input in shader.GetInputs():
        name = shade_input.GetBaseName()
        output, value = _value(shade_input)
        if name == "opacity" and (output or (value is not None and value != 1)) \
                or name == "opacityThreshold" and (output or value):
            problems.append("прозорість не підтримується")
        elif name == "useSpecularWorkflow" and value:
            problems.append("specular workflow не підтримується")
        elif output and name not in TEXTURED_INPUTS:
            problems.append(f"{name}: текстура на цьому вході не підтримується")
        elif output:
            texture = _texture(value, output, name, package, entries, problems)
            if texture:
                result.inputs[name] = texture
        elif value is not None:
            result.inputs[name] = value
    return result


def _uv_names(materials):
    return {t.uv for m in materials for t in m.inputs.values() if isinstance(t, Texture)}


def _primvar(source, sizes, name, problems):
    values, interpolation, indices = source
    result = Primvar(list(values or []), str(interpolation), list(indices or []))
    if not result.values:
        problems.append(f"немає {name}")
    elif len(result.indices or result.values) < sizes.get(result.interpolation, 0):
        problems.append(f"{name}: замало значень")
    return result


def read(path, rotate_y, surface):
    """Model with vertices in metres, rotated and with the pivot at the origin."""
    package = os.path.realpath(path)
    try:
        stage = Usd.Stage.Open(package)
        layers, assets, unresolved = UsdUtils.ComputeAllDependencies(package)
        entries = _zip_entries(package)
    except Exception as e:  # pxr raises its own types for a broken file
        raise ModelError("E_MODEL_UNSUPPORTED", [f"файл не читається: {e}"]) from e
    problems = []
    outside = [a for a in [layer.identifier for layer in layers] + list(assets)
               if a != package and not a.startswith(package + "[")]
    if outside or unresolved:
        problems.append("зовнішні або відсутні посилання")
    if UsdGeom.GetStageUpAxis(stage) != "Y":
        problems.append("вісь вгору не Y")
    if UsdGeom.GetStageMetersPerUnit(stage) != 1:
        problems.append("metersPerUnit не дорівнює 1")

    cache = UsdGeom.XformCache()
    materials, found, meshes = [], {}, []

    def material_index(prim):
        material = UsdShade.MaterialBindingAPI(prim).ComputeBoundMaterial()[0]
        if not material:
            return None
        if material.GetPath() not in found:
            found[material.GetPath()] = len(materials)
            materials.append(_material(material, package, entries, problems))
        return found[material.GetPath()]

    for prim in stage.Traverse(Usd.TraverseInstanceProxies()):
        kind = str(prim.GetTypeName())
        if any(a.GetNumTimeSamples() for a in prim.GetAttributes()):
            problems.append(f"анімація: {prim.GetPath()}")
        if kind.startswith("Skel") or kind == "BlendShape" \
                or "SkelBindingAPI" in prim.GetAppliedSchemas():
            problems.append(f"скелет: {prim.GetPath()}")
        if prim.IsA(UsdGeom.PointInstancer) \
                or (prim.IsA(UsdGeom.Gprim) and not prim.IsA(UsdGeom.Mesh)):
            problems.append(f"геометрія не mesh: {prim.GetPath()}")
        if not prim.IsA(UsdGeom.Mesh):
            continue
        mesh = UsdGeom.Mesh(prim)
        if mesh.ComputeVisibility() == "invisible" or mesh.ComputePurpose() in ("guide", "proxy"):
            continue
        world = cache.GetLocalToWorldTransform(prim)  # every transform up to and including the root
        determinant = world.GetDeterminant3()
        if determinant < 0:
            problems.append(f"дзеркальна трансформація: {prim.GetPath()}")
        if determinant == 0:
            raise ModelError("E_MODEL_SIZE", [f"вироджена трансформація: {prim.GetPath()}"])
        counts = list(mesh.GetFaceVertexCountsAttr().Get() or [])
        indices = list(mesh.GetFaceVertexIndicesAttr().Get() or [])
        points = [world.Transform(Gf.Vec3d(p)) for p in mesh.GetPointsAttr().Get() or []]
        if not indices or sum(counts) != len(indices) \
                or not 0 <= min(indices) <= max(indices) < len(points):
            problems.append(f"пошкоджена геометрія: {prim.GetPath()}")
            continue
        sizes = {"constant": 1, "uniform": len(counts), "vertex": len(points),
                 "varying": len(points), "faceVarying": len(indices)}
        primvars = UsdGeom.PrimvarsAPI(prim)
        normals = primvars.GetPrimvar("normals")
        if normals.HasValue():
            normals = (normals.Get(), normals.GetInterpolation(), normals.GetIndices())
        else:
            normals = (mesh.GetNormalsAttr().Get(), mesh.GetNormalsInterpolation(), None)
        normals = _primvar(normals, sizes, "нормалей", problems)
        linear = Gf.Matrix3d(*[world[r][c] for r in range(3) for c in range(3)])
        normal_matrix = linear.GetInverse().GetTranspose()
        normals.values = [(Gf.Vec3d(n) * normal_matrix).GetNormalized() for n in normals.values]

        subsets = []
        for subset in UsdShade.MaterialBindingAPI(prim).GetMaterialBindSubsets():
            subsets.append((subset.GetPrim().GetName(), list(subset.GetIndicesAttr().Get()),
                            material_index(subset.GetPrim())))
        material = material_index(prim)
        covered = {f for _, faces, m in subsets if m is not None for f in faces}
        if material is None and len(covered) < len(counts):
            problems.append(f"грані без матеріалу: {prim.GetPath()}")

        if len(_uv_names(materials)) > 1:
            problems.append("текстури читають різні розгортки")
        uv = primvars.GetPrimvar(min(_uv_names(materials), default="st"))
        uv = (uv.Get(), uv.GetInterpolation(), uv.GetIndices()) if uv.HasValue() else (None, "", None)
        uv = _primvar(uv, sizes, "розгортки", problems)
        meshes.append(Mesh(prim.GetName(), points, counts, indices, normals, uv, material, subsets,
                           bool(mesh.GetDoubleSidedAttr().Get()),
                           mesh.GetOrientationAttr().Get() == "leftHanded"))
    if not meshes and not problems:
        problems.append("немає жодного mesh")
    if problems:
        raise ModelError("E_MODEL_UNSUPPORTED", list(dict.fromkeys(problems)))
    dimensions = _place(meshes, rotate_y, surface)
    return Model(stage.Flatten(), meshes, materials,
                 min(_uv_names(materials), default="st"), dimensions)


def bounds(points):
    return tuple(map(min, zip(*points))), tuple(map(max, zip(*points)))


def pivot(low, high, surface):
    """Centre of the bottom face for floor, of the back (-Z) for wall, of the top for ceiling."""
    x, y, z = ((a + b) / 2 for a, b in zip(low, high))
    return {"floor": (x, low[1], z), "wall": (x, y, low[2]), "ceiling": (x, high[1], z)}[surface]


def _place(meshes, rotate_y, surface):
    sin, cos = round(math.sin(math.radians(rotate_y))), round(math.cos(math.radians(rotate_y)))

    def turn(v):  # counter-clockwise seen from above: 90 brings +Z to +X
        return Gf.Vec3d(v[0] * cos + v[2] * sin, v[1], -v[0] * sin + v[2] * cos)

    for mesh in meshes:
        mesh.points = [turn(p) for p in mesh.points]
        mesh.normals.values = [turn(n) for n in mesh.normals.values]
    low, high = bounds([m.points[i] for m in meshes for i in set(m.indices)])
    dimensions = tuple(b - a for a, b in zip(low, high))
    if max(dimensions) > MAX_DIMENSION or min(round(d, 3) for d in dimensions) <= 0:
        raise ModelError("E_MODEL_SIZE", ["габарити {:.3f} x {:.3f} x {:.3f} м".format(*dimensions)])
    origin = Gf.Vec3d(*pivot(low, high, surface))
    for mesh in meshes:
        mesh.points = [p - origin for p in mesh.points]
    return dimensions


def limit_texture(data):
    """Textures with a side above 2048 px are scaled down; the rest are copied byte for byte."""
    with Image.open(io.BytesIO(data)) as image:
        if max(image.size) <= MAX_TEXTURE_SIDE:
            return data
        kind = image.format
        image.thumbnail((MAX_TEXTURE_SIDE, MAX_TEXTURE_SIDE), Image.Resampling.LANCZOS)
        out = io.BytesIO()
        image.save(out, kind, **({"quality": 92, "subsampling": 0} if kind == "JPEG" else {}))
        return out.getvalue()


def _fix_shaders(material):
    """Two things the originals get wrong and the validator rejects; neither changes the look."""
    for prim in Usd.PrimRange(material.GetPrim()):
        shader = UsdShade.Shader(prim)
        if shader and str(shader.GetIdAttr().Get()).startswith("UsdPrimvarReader"):
            varname = shader.GetInput("varname")
            if varname and varname.GetTypeName() == Sdf.ValueTypeNames.Token \
                    and varname.Get() is not None:
                value = str(varname.Get())
                prim.RemoveProperty("inputs:varname")
                shader.CreateInput("varname", Sdf.ValueTypeNames.String).Set(value)
    surface = material.ComputeSurfaceSource()[0]
    output, texture = _value(surface.GetInput("normal"))
    if output:  # a normal map is data, not colour
        texture.CreateInput("sourceColorSpace", Sdf.ValueTypeNames.Token).Set("raw")


def write_usdz(model, target, work_dir):
    """Every node keeps an identity transform: it is all baked into the points and normals."""
    work = Path(work_dir)
    usdc = work / "model.usdc"
    stage = Usd.Stage.CreateNew(str(usdc))
    UsdGeom.SetStageUpAxis(stage, UsdGeom.Tokens.y)
    UsdGeom.SetStageMetersPerUnit(stage, 1)
    stage.SetDefaultPrim(UsdGeom.Xform.Define(stage, "/Root").GetPrim())
    UsdGeom.Scope.Define(stage, "/Root/Materials")

    materials, originals = [], {}  # originals: authored asset path -> resolved path
    flat = Usd.Stage.Open(model.layer)
    for i, material in enumerate(model.materials):
        path = Sdf.Path(f"/Root/Materials/Material_{i}")
        Sdf.CopySpec(model.layer, material.path, stage.GetRootLayer(), path)
        materials.append(UsdShade.Material(stage.GetPrimAtPath(path)))
        _fix_shaders(materials[-1])
        for prim in Usd.PrimRange(flat.GetPrimAtPath(material.path)):
            file = prim.GetAttribute("inputs:file")
            if file and file.Get():
                originals[file.Get().path] = file.Get().resolvedPath or file.Get().path

    textures = {}  # archive name -> file on disk

    def rename(asset):
        resolved = originals.get(asset, asset)
        if "[" not in resolved:
            return asset
        package, inside = resolved[:-1].split("[", 1)
        data = limit_texture(_zip_entries(package)[inside])
        stem = "".join(c if c.isascii() and (c.isalnum() or c in "_-") else "_"
                       for c in Path(inside).stem)
        name, n = f"textures/{stem}.{image_format(data)}", 1
        while name in textures and textures[name].read_bytes() != data:
            name, n = f"textures/{stem}_{n}.{image_format(data)}", n + 1
        textures[name] = work / name.replace("/", "_")
        textures[name].write_bytes(data)
        return name

    UsdUtils.ModifyAssetPaths(stage.GetRootLayer(), rename)

    for i, mesh in enumerate(model.meshes):
        out = UsdGeom.Mesh.Define(stage, f"/Root/{mesh.name}_{i}")
        points = Vt.Vec3fArray([Gf.Vec3f(p) for p in mesh.points])
        out.CreatePointsAttr(points)
        out.CreateFaceVertexCountsAttr(mesh.counts)
        out.CreateFaceVertexIndicesAttr(mesh.indices)
        out.CreateExtentAttr(UsdGeom.PointBased.ComputeExtent(points))
        out.CreateSubdivisionSchemeAttr(UsdGeom.Tokens.none)
        out.CreateDoubleSidedAttr(mesh.double_sided)
        if mesh.left_handed:
            out.CreateOrientationAttr(UsdGeom.Tokens.leftHanded)
        api = UsdGeom.PrimvarsAPI(out.GetPrim())
        for name, kind, source, values in (
                ("normals", Sdf.ValueTypeNames.Normal3fArray, mesh.normals,
                 Vt.Vec3fArray([Gf.Vec3f(n) for n in mesh.normals.values])),
                (model.uv_name, Sdf.ValueTypeNames.TexCoord2fArray, mesh.uv,
                 Vt.Vec2fArray([Gf.Vec2f(*v) for v in mesh.uv.values]))):
            primvar = api.CreatePrimvar(name, kind, source.interpolation)
            primvar.Set(values)
            if source.indices:
                primvar.SetIndices(Vt.IntArray(source.indices))
        binding = UsdShade.MaterialBindingAPI.Apply(out.GetPrim())
        if mesh.material is not None:
            binding.Bind(materials[mesh.material])
        for name, faces, material in mesh.subsets:
            subset = binding.CreateMaterialBindSubset(name, Vt.IntArray(faces))
            if material is not None:
                UsdShade.MaterialBindingAPI.Apply(subset.GetPrim()).Bind(materials[material])
    stage.GetRootLayer().Save()

    writer = Sdf.ZipFileWriter.CreateNew(str(target))
    for name, file in [("model.usdc", usdc), *textures.items()]:  # the .usdc goes first
        os.utime(file, (ZIP_TIME, ZIP_TIME))
        writer.AddFile(str(file), name)
    writer.Save()


def read_back(path):
    """Points of a written USDZ and the list of rules it breaks."""
    stage = Usd.Stage.Open(str(path))
    problems, points = [], []
    if UsdGeom.GetStageUpAxis(stage) != "Y" or UsdGeom.GetStageMetersPerUnit(stage) != 1:
        problems.append("upAxis чи metersPerUnit")
    if not stage.GetDefaultPrim():
        problems.append("немає defaultPrim")
    for prim in stage.Traverse():
        xform = UsdGeom.Xformable(prim)
        if xform and xform.GetLocalTransformation() != Gf.Matrix4d(1):
            problems.append(f"трансформація у {prim.GetPath()}")
        if prim.IsA(UsdGeom.Mesh):
            mesh = UsdGeom.Mesh(prim)
            all_points = mesh.GetPointsAttr().Get()
            points += [tuple(all_points[i]) for i in set(mesh.GetFaceVertexIndicesAttr().Get())]
    # usd-core 26.11 has no UsdUtils.ComplianceChecker; UsdValidation is its successor.
    registry = UsdValidation.ValidationRegistry()
    validators = UsdValidation.ValidationContext(registry.GetOrLoadAllValidators())
    problems += [f"UsdValidation: {e.GetIdentifier()}: {e.GetMessage()}"
                 for e in validators.Validate(stage)
                 if e.GetType() == UsdValidation.ValidationErrorType.Error]
    with zipfile.ZipFile(path) as z:
        entries = z.infolist()
        if not entries or not entries[0].filename.endswith(".usdc"):
            problems.append("перший файл архіву не .usdc")
        for entry in entries:
            with open(path, "rb") as f:  # data starts after the 30-byte header, name and extra
                f.seek(entry.header_offset + 26)
                name_length, extra_length = struct.unpack("<HH", f.read(4))
            start = entry.header_offset + 30 + name_length + extra_length
            if entry.compress_type != zipfile.ZIP_STORED or start % 64:
                problems.append(f"{entry.filename}: стиснення або вирівнювання не 64 байти")
    return points, problems
