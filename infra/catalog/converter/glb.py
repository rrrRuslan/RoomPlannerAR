"""Writes and re-reads the Android GLB (glTF 2.0, one buffer, one node without a transform)."""

import io
import json
import struct

from PIL import Image

from model import Texture, image_format, limit_texture

WRAP = {"clamp": 33071, "mirror": 33648}  # anything else repeats
MIME = {"jpg": "image/jpeg", "png": "image/png"}
FLOAT, USHORT, UINT = 5126, 5123, 5125


def _channel(texture):
    with Image.open(io.BytesIO(texture.data)) as image:
        return image.convert("RGBA").getchannel("RGBA".index(texture.channel[0].upper()))


def metallic_roughness(roughness, metallic):
    """One JPEG with roughness in G and metallic in B; a constant side is 255 (factor applies)."""
    bands = [_channel(t) if t else None for t in (roughness, metallic)]
    size = max((b.size for b in bands if b), key=lambda s: s[0] * s[1])
    scale = min(1, 2048 / max(size))
    size = (round(size[0] * scale), round(size[1] * scale))
    bands = [b.resize(size, Image.Resampling.LANCZOS) if b else Image.new("L", size, 255)
             for b in bands]
    out = io.BytesIO()
    merged = Image.merge("RGB", [Image.new("L", size, 255), *bands])
    merged.save(out, "JPEG", quality=92, subsampling=0)  # no chroma subsampling: channels would mix
    return out.getvalue()


class _Builder:
    def __init__(self):
        self.binary = bytearray()
        self.gltf = {"asset": {"version": "2.0", "generator": "roomplannerar-catalog"},
                     "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"mesh": 0}]}
        self.seen = {}

    def add(self, name, value):
        items = self.gltf.setdefault(name, [])
        items.append(value)
        return len(items) - 1

    def view(self, data, target=None):
        self.binary += b"\0" * (-len(self.binary) % 4)
        view = {"buffer": 0, "byteOffset": len(self.binary), "byteLength": len(data)}
        if target:
            view["target"] = target
        self.binary += data
        return self.add("bufferViews", view)

    def texture(self, data, wrap):
        if (data, wrap) not in self.seen:
            if data not in self.seen:
                self.seen[data] = self.add("images", {"bufferView": self.view(data),
                                                      "mimeType": MIME[image_format(data)]})
            sampler = self.add("samplers", {"wrapS": WRAP.get(wrap[0], 10497),
                                            "wrapT": WRAP.get(wrap[1], 10497)})
            self.seen[data, wrap] = self.add("textures", {"sampler": sampler,
                                                          "source": self.seen[data]})
        return {"index": self.seen[data, wrap]}

    def occlusion(self, texture):
        """glTF reads occlusion from R."""
        data = texture.data
        if texture.channel not in ("r", "rgb"):
            out = io.BytesIO()
            _channel(texture).save(out, "PNG")
            data = out.getvalue()
        return self.texture(limit_texture(data), texture.wrap)

    def material(self, material, double_sided):
        inputs = material.inputs

        def split(name, default):
            value = inputs.get(name, default)
            return (value, None) if isinstance(value, Texture) else (None, value)

        diffuse, color = split("diffuseColor", (0.18, 0.18, 0.18))
        roughness, roughness_value = split("roughness", 0.5)
        metallic, metallic_value = split("metallic", 0.0)
        color = diffuse.scale[:3] if diffuse else color
        pbr = {"baseColorFactor": [*(float(c) for c in color), 1.0],
               "roughnessFactor": 1.0 if roughness else float(roughness_value),
               "metallicFactor": 1.0 if metallic else float(metallic_value)}
        result = {"pbrMetallicRoughness": pbr, "doubleSided": double_sided}
        if diffuse:
            pbr["baseColorTexture"] = self.texture(limit_texture(diffuse.data), diffuse.wrap)
        if roughness or metallic:
            pbr["metallicRoughnessTexture"] = self.texture(
                metallic_roughness(roughness, metallic), (roughness or metallic).wrap)
        if normal := split("normal", None)[0]:
            result["normalTexture"] = self.texture(limit_texture(normal.data), normal.wrap)
        if occlusion := split("occlusion", None)[0]:
            result["occlusionTexture"] = self.occlusion(occlusion)
        emissive, glow = split("emissiveColor", (0, 0, 0))
        if emissive:
            result["emissiveTexture"] = self.texture(limit_texture(emissive.data), emissive.wrap)
            result["emissiveFactor"] = [1.0, 1.0, 1.0]
        elif any(glow):
            result["emissiveFactor"] = [min(1.0, float(c)) for c in glow]
        return self.add("materials", result)

    def accessor(self, rows, kind, component, target, with_bounds=False):
        flat = [v for row in rows for v in row]
        code = {FLOAT: "f", USHORT: "H", UINT: "I"}[component]
        data = struct.pack(f"<{len(flat)}{code}", *flat)
        result = {"bufferView": self.view(data, target), "componentType": component,
                  "count": len(rows), "type": kind}
        if with_bounds:
            width = len(rows[0])
            stored = struct.unpack(f"<{len(flat)}{code}", data)
            result["min"] = [min(stored[i::width]) for i in range(width)]
            result["max"] = [max(stored[i::width]) for i in range(width)]
        return self.add("accessors", result)


def _primitives(model):
    """(material, double sided) -> vertices and triangle indices of all meshes using it."""
    groups = {}
    for number, mesh in enumerate(model.meshes):
        face_material = [mesh.material] * len(mesh.counts)
        for _, faces, material in mesh.subsets:
            if material is not None:
                for face in faces:
                    face_material[face] = material
        corner = 0
        for face, count in enumerate(mesh.counts):
            seen, vertices, indices = groups.setdefault(
                (face_material[face], mesh.double_sided), ({}, [], []))
            polygon = []
            for c in range(corner, corner + count):
                point = mesh.indices[c]
                key = (number, point,
                       mesh.normals.index(c, face, point), mesh.uv.index(c, face, point))
                if key not in seen:
                    seen[key] = len(vertices)
                    u, v = mesh.uv.values[key[3]]
                    normal = mesh.normals.values[key[2]]
                    if not any(normal):
                        normal = (0.0, 1.0, 0.0)  # a zero normal of the original is invalid glTF
                    # USD has the texture origin at the bottom, glTF at the top.
                    vertices.append((tuple(mesh.points[point]), tuple(normal), (u, 1 - v)))
                polygon.append(seen[key])
            if mesh.left_handed:
                polygon.reverse()
            for i in range(1, count - 1):
                indices += [polygon[0], polygon[i], polygon[i + 1]]
            corner += count
    return groups


def write(model, target):
    builder = _Builder()
    primitives = []
    for (material, double_sided), (_, vertices, indices) in _primitives(model).items():
        positions, normals, uvs = zip(*vertices)
        primitives.append({
            "attributes": {
                "POSITION": builder.accessor(positions, "VEC3", FLOAT, 34962, with_bounds=True),
                "NORMAL": builder.accessor(normals, "VEC3", FLOAT, 34962),
                "TEXCOORD_0": builder.accessor(uvs, "VEC2", FLOAT, 34962)},
            "indices": builder.accessor([(i,) for i in indices], "SCALAR",
                                        USHORT if len(vertices) < 65535 else UINT, 34963),
            "material": builder.material(model.materials[material], double_sided)})
    builder.gltf["meshes"] = [{"primitives": primitives}]
    builder.binary += b"\0" * (-len(builder.binary) % 4)
    builder.gltf["buffers"] = [{"byteLength": len(builder.binary)}]
    text = json.dumps(builder.gltf, separators=(",", ":")).encode()
    text += b" " * (-len(text) % 4)
    with open(target, "wb") as f:
        f.write(struct.pack("<4sII", b"glTF", 2, 28 + len(text) + len(builder.binary)))
        f.write(struct.pack("<I4s", len(text), b"JSON") + text)
        f.write(struct.pack("<I4s", len(builder.binary), b"BIN\0") + builder.binary)


def parse(path):
    """(glTF JSON, binary chunk) of a GLB file."""
    with open(path, "rb") as f:
        data = f.read()
    length = struct.unpack_from("<I", data, 12)[0]
    return json.loads(data[20:20 + length]), data[28 + length:]


def rows(gltf, binary, index):
    accessor = gltf["accessors"][index]
    view = gltf["bufferViews"][accessor["bufferView"]]
    width = {"SCALAR": 1, "VEC2": 2, "VEC3": 3}[accessor["type"]]
    code = {FLOAT: "f", USHORT: "H", UINT: "I"}[accessor["componentType"]]
    values = struct.unpack_from(f"<{accessor['count'] * width}{code}", binary, view["byteOffset"])
    return [values[i:i + width] for i in range(0, len(values), width)]


def read_back(path):
    """Points of a written GLB and the list of rules its structure breaks."""
    gltf, binary = parse(path)
    problems = [f"трансформація у вузлі {i}" for i, node in enumerate(gltf["nodes"])
                if {"matrix", "translation", "rotation", "scale"} & node.keys()]
    points = [p for mesh in gltf["meshes"] for primitive in mesh["primitives"]
              for p in rows(gltf, binary, primitive["attributes"]["POSITION"])]
    return points, problems
