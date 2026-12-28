"""The human-written description of the catalog and the guide (contracts/catalog/README.md, 1)."""

import json
import re
from pathlib import Path

ID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
KEY = re.compile(r"[a-z0-9-]+")
SURFACES = ("floor", "wall", "ceiling")
SECTIONS = ("designs", "scans")
OPTIONAL_FILE = "guide.json"


def text(limit):
    return lambda v: isinstance(v, str) and 1 <= len(v) <= limit


def is_bool(v):
    return isinstance(v, bool)


def is_path(v):
    """Relative ASCII path inside the originals directory; URLs carry tokens and are refused."""
    return (isinstance(v, str) and bool(v) and v.isascii() and v.isprintable()
            and ":" not in v and "\\" not in v and not v.startswith("/")
            and ".." not in v.split("/"))


def keys(limit):
    return lambda v: (isinstance(v, list) and len(v) <= limit
                      and all(isinstance(k, str) for k in v) and len(set(v)) == len(v))


def one_key(v):
    return isinstance(v, str)


# list name -> (file, max items, required fields, optional fields)
LISTS = {
    "rooms": ("menu.json", 100,
              {"name": text(100), "active": is_bool, "tag": one_key, "categories": keys(50)},
              {"poster": is_path, "icon": is_path}),
    "categories": ("menu.json", 500, {"name": text(100), "active": is_bool}, {"poster": is_path}),
    "tagTypes": ("tags.json", 50, {"name": text(50), "isRoom": is_bool}, {}),
    "tags": ("tags.json", 1000, {"name": text(50), "type": one_key}, {"icon": is_path}),
    "models": ("models.json", None,
               {"name": text(100), "published": is_bool,
                "version": lambda v: type(v) is int and 1 <= v <= 2147483647,
                "category": one_key, "tags": keys(20),
                "surface": lambda v: v in SURFACES, "canHoldItems": is_bool,
                "canBePlacedOnItem": is_bool, "source": is_path},
               {"rotateY": lambda v: type(v) is int and v in (0, 90, 180, 270),
                "preview": is_path}),
    "topics": ("guide.json", 200,
               {"title": text(120), "section": lambda v: v in SECTIONS, "published": is_bool,
                "video": is_path},
               {"icon": is_path, "platforms": lambda v: v in (["ios"], ["android"])}),
}
MAX_PUBLISHED_MODELS = 1000
# Fields that name an image and the longest side allowed for it.
IMAGE_FIELDS = {"rooms": {"poster": 1024, "icon": 128}, "categories": {"poster": 512},
                "tags": {"icon": 128}, "models": {"preview": 512}, "topics": {"icon": 128}}


def load(directory, errors):
    """Returns {list name: items} with only the items that are safe to use further."""
    directory = Path(directory)
    result = {name: [] for name in LISTS}
    files = {}
    for filename in dict.fromkeys(spec[0] for spec in LISTS.values()):
        names = [n for n, spec in LISTS.items() if spec[0] == filename]
        if filename == OPTIONAL_FILE and not (directory / filename).exists():
            continue
        try:
            data = json.loads((directory / filename).read_text("utf-8"))
        except (OSError, ValueError) as e:
            errors.add("E_SOURCE_INVALID", filename, f"не читається: {e}")
            continue
        if not isinstance(data, dict) or set(data) != set(names) \
                or not all(isinstance(data[n], list) for n in names):
            errors.add("E_SOURCE_INVALID", filename, f"потрібні лише списки: {', '.join(names)}")
            continue
        files.update(data)
    ids = set()
    for name, items in files.items():
        _, limit, required, optional = LISTS[name]
        if limit and len(items) > limit:
            errors.add("E_SOURCE_INVALID", name, f"понад {limit} елементів")
        seen = set()
        for index, item in enumerate(items):
            where = f"{name}[{index}]"
            if not isinstance(item, dict):
                errors.add("E_SOURCE_INVALID", where, "не обʼєкт")
                continue
            key, id_ = item.get("key"), item.get("id")
            problems = []
            if not (isinstance(key, str) and KEY.fullmatch(key)):
                problems.append("key: потрібно [a-z0-9-]")
            else:
                where = key
                if key in seen:
                    problems.append("key повторюється")
                seen.add(key)
            if not (isinstance(id_, str) and ID.fullmatch(id_)):
                problems.append("id: потрібен UUID v4 у нижньому регістрі")
            elif id_ in ids:
                problems.append("id повторюється")
            else:
                ids.add(id_)
            problems += [f"невідоме поле {f}" for f in item
                         if f not in {"id", "key", *required, *optional}]
            problems += [f"немає поля {f}" for f in required if f not in item]
            problems += [f"неприпустиме значення поля {f}"
                         for f, ok in {**required, **optional}.items()
                         if f in item and not ok(item[f])]
            for problem in problems:
                errors.add("E_SOURCE_INVALID", where, problem)
            if not problems:
                result[name].append(item)
    _check_links(result, errors)
    return result


def _check_links(result, errors):
    by_key = {name: {i["key"]: i for i in items} for name, items in result.items()}

    def link(item, key, target):
        if key not in by_key[target]:
            errors.add("E_SOURCE_INVALID", item["key"], f"немає {target} з key '{key}'")
        return by_key[target].get(key)

    for room in result["rooms"]:
        for key in room["categories"]:
            link(room, key, "categories")
        tag = link(room, room["tag"], "tags")
        if tag and not by_key["tagTypes"].get(tag["type"], {}).get("isRoom"):
            errors.add("E_SOURCE_INVALID", room["key"], "tag кімнати має бути тегом типу з isRoom")
    for tag in result["tags"]:
        link(tag, tag["type"], "tagTypes")
    for model in result["models"]:
        link(model, model["category"], "categories")
        for key in model["tags"]:
            link(model, key, "tags")
        if model["surface"] != "floor" and (model["canHoldItems"] or model["canBePlacedOnItem"]):
            errors.add("E_SOURCE_INVALID", model["key"],
                       "canHoldItems і canBePlacedOnItem лише для floor")
    if sum(m["published"] for m in result["models"]) > MAX_PUBLISHED_MODELS:
        errors.add("E_SOURCE_INVALID", "models", f"понад {MAX_PUBLISHED_MODELS} опублікованих")
    # The onboarding intro video is the first published topic of `designs`: same on every device.
    intro = next((t for t in result["topics"] if t["published"] and t["section"] == "designs"), None)
    if intro and "platforms" in intro:
        errors.add("E_SOURCE_INVALID", intro["key"], "вступна тема не може мати platforms")


def image_paths(catalog):
    """{path: longest side allowed} of the images that the published content shows."""
    paths = {}
    for name, fields in IMAGE_FIELDS.items():
        for item in catalog[name]:
            if not item.get("published", True):
                continue
            for field, side in fields.items():
                if field in item:
                    paths[item[field]] = max(side, paths.get(item[field], 0))
    return paths
