"""The render, check and verify commands: everything that works without the originals."""

import json
import re
import subprocess
import uuid
from pathlib import Path

import source
from common import Errors, UsageError, dump_json, read_lock, sha256_file

NAMESPACE = uuid.UUID("51ebadb9-1837-4534-9cd2-b18aa0c184e6")
FILE_NAME = re.compile(r"[0-9a-f]{64}\.(usdz|glb|png|jpg|mp4)")


def asset_id(name):
    return str(uuid.uuid5(NAMESPACE, name))


def build(catalog, lock, errors, guide=False):
    """{file name: document} for the backend; reports what the lock is missing."""
    assets = {}
    ids = {name: {i["key"]: i["id"] for i in items} for name, items in catalog.items()}

    def add(name, extension, file, content_type):
        identifier = asset_id(name)
        assets[identifier] = {"file": f"{file['sha256']}.{extension}", "contentType": content_type,
                              "sizeBytes": file["sizeBytes"], "sha256": file["sha256"]}
        return "{{assetBaseUrl}}/api/v1/assets/" + identifier

    def image(item, field, target, url_field):
        if field not in item:
            return
        entry = lock["images"].get(item[field])
        if not entry:
            errors.add("E_LOCK_STALE", item[field], "немає в lock: запустіть convert")
            return
        file = entry["file"]
        extension = "png" if file["contentType"] == "image/png" else "jpg"
        target[url_field] = add(f"image/{file['sha256']}", extension, file, file["contentType"])

    rooms, categories, tags, models = [], [], [], []
    for item in catalog["rooms"]:
        room = {"id": item["id"], "name": item["name"]}
        image(item, "poster", room, "posterUrl")
        image(item, "icon", room, "iconUrl")
        rooms.append({**room, "active": item["active"], "tagId": ids["tags"][item["tag"]],
                      "categoryIds": [ids["categories"][k] for k in item["categories"]]})
    for item in catalog["categories"]:
        category = {"id": item["id"], "name": item["name"]}
        image(item, "poster", category, "posterUrl")
        categories.append({**category, "active": item["active"]})
    for item in catalog["tags"]:
        tag = {"id": item["id"], "name": item["name"], "typeId": ids["tagTypes"][item["type"]]}
        image(item, "icon", tag, "iconUrl")
        tags.append(tag)
    for item in catalog["models"]:
        if not item["published"]:
            continue
        entry = lock["models"].get(item["id"])
        described = (item.get("rotateY", 0), item["surface"])
        if not entry or (entry["rotateY"], entry["surface"]) != described:
            errors.add("E_LOCK_STALE", item["key"], "lock не відповідає опису: запустіть convert")
            continue
        model = {"id": item["id"], "name": item["name"]}
        image(item, "preview", model, "previewUrl")
        files = {}
        for platform, extension, content_type in (("ios", "usdz", "model/vnd.usdz+zip"),
                                                  ("android", "glb", "model/gltf-binary")):
            file = entry[platform]
            url = add(f"model/{item['id']}/{item['version']}/{platform}/{file['sha256']}",
                      extension, file, content_type)
            files[platform] = {"url": url, "format": extension, "sizeBytes": file["sizeBytes"],
                               "sha256": file["sha256"]}
        placement = {f: item[f] for f in ("surface", "canHoldItems", "canBePlacedOnItem")}
        models.append({**model, "version": item["version"],
                       "categoryId": ids["categories"][item["category"]],
                       "tagIds": [ids["tags"][k] for k in item["tags"]],
                       "placement": placement, "dimensions": entry["dimensions"], "files": files})
    topics, positions = [], {}
    for item in catalog["topics"]:
        if not item["published"]:
            continue
        entry = lock["videos"].get(item["video"])
        if not entry:
            errors.add("E_LOCK_STALE", item["video"], "немає в lock: запустіть convert")
            continue
        position = positions.get(item["section"], 0)
        positions[item["section"]] = position + 1
        topic = {"id": item["id"], "section": item["section"], "position": position,
                 "title": item["title"]}
        image(item, "icon", topic, "iconUrl")
        file = entry["file"]
        topic["videoUrl"] = add(f"video/{file['sha256']}", "mp4", file, file["contentType"])
        if "platforms" in item:
            topic["platforms"] = item["platforms"]
        topics.append(topic)
    tag_types = [{f: t[f] for f in ("id", "name", "isRoom")} for t in catalog["tagTypes"]]
    documents = {"guide.json": {"topics": topics}} if guide else {}
    return {**documents, "catalog-menu.json": {"rooms": rooms, "categories": categories},
            "catalog-tags.json": {"tagTypes": tag_types, "tags": tags},
            "catalog-models.json": {"models": models},
            "assets.json": {"assets": dict(sorted(assets.items()))}}


def render(layout, check=False):
    errors = Errors()
    catalog = source.load(layout.source, errors)
    if errors:
        return errors
    documents = build(catalog, read_lock(layout), errors, (layout.source / "guide.json").is_file())
    if errors:
        return errors
    for name, document in documents.items():
        path, text = layout.generated / name, dump_json(document)
        if check:
            if not path.is_file() or path.read_bytes() != text.encode():
                errors.add("E_GENERATED_STALE", name, "неактуальний: запустіть render")
        else:
            layout.generated.mkdir(parents=True, exist_ok=True)
            path.write_text(text, "utf-8")
    return errors


def check_base(layout, base):
    """Rules for ids and versions against the description and lock of another git ref."""

    def git(*args):
        return subprocess.run(["git", "-C", str(layout.root), *args], capture_output=True)

    if base.startswith("-") \
            or git("rev-parse", "--verify", "--quiet", f"{base}^{{commit}}").returncode:
        raise UsageError(f"немає git-ref '{base}'")

    def at_base(path):
        done = git("show", f"{base}:{path.relative_to(layout.root).as_posix()}")
        return json.loads(done.stdout) if done.returncode == 0 else None

    errors = Errors()
    catalog = source.load(layout.source, errors)
    if errors:
        return errors
    old_source = at_base(layout.source / "models.json") or {"models": []}
    old_lock = (at_base(layout.lock) or {}).get("models", {})
    lock = read_lock(layout)["models"]
    topics = {t["id"] for t in catalog["topics"]}
    for old in (at_base(layout.source / "guide.json") or {"topics": []})["topics"]:
        if old["id"] not in topics:
            errors.add("E_ID_REMOVED", old["key"], f"id {old['id']} зник з опису")
    current = {m["id"]: m for m in catalog["models"]}
    for old in old_source["models"]:
        model = current.get(old["id"])
        if not model:
            errors.add("E_ID_REMOVED", old["key"], f"id {old['id']} зник з опису")
            continue
        before, after = old_lock.get(old["id"]), lock.get(old["id"])
        changed = before and after and any(before[p]["sha256"] != after[p]["sha256"]
                                           for p in ("ios", "android"))
        if model["version"] < old["version"]:
            errors.add("E_VERSION", model["key"], f"version зменшився з {old['version']}")
        elif changed and model["version"] == old["version"]:
            errors.add("E_VERSION", model["key"], "файл моделі змінився: збільште version")
    return errors


def verify(layout, files):
    """Every file of assets.json is in the directory with the expected size and SHA-256."""
    path = layout.generated / "assets.json"
    if not path.is_file() or not Path(files).is_dir():
        raise UsageError(f"потрібні {path} і каталог --files")
    errors = Errors()
    for asset in json.loads(path.read_text("utf-8"))["assets"].values():
        name = asset["file"]
        file = Path(files) / name
        if not FILE_NAME.fullmatch(name) or not file.is_file():
            errors.add("E_ASSET_INVALID", name, "файлу немає")
        elif file.stat().st_size != asset["sizeBytes"]:
            errors.add("E_ASSET_INVALID", name, "інший розмір")
        elif sha256_file(file) != asset["sha256"]:
            errors.add("E_ASSET_INVALID", name, "інший SHA-256")
    return list(dict.fromkeys(errors))
