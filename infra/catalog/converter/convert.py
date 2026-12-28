"""The convert command: originals -> ready files named by SHA-256, and files.lock.json."""

import io
import os
import shutil
import subprocess
import tempfile
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from PIL import Image, ImageOps

import glb
import model as usd
import source
import video
from common import Errors, UsageError, dump_json, read_lock, sha256_file

CONVERTER_VERSION = "1.0.0"
MAX_MODEL_BYTES = 20 * 1024 * 1024
MAX_IMAGE_BYTES = 500 * 1024
MAX_VIDEO_BYTES = 20 * 1024 * 1024
TOLERANCE = 0.001
HERE = Path(__file__).resolve().parent


def node_path():
    node = shutil.which("node")
    if not node or not (HERE / "node_modules/gltf-validator").is_dir():
        raise UsageError("потрібні node і `npm ci --ignore-scripts` у каталозі конвертера")
    return node


def validate_glb(path):
    done = subprocess.run([node_path(), str(HERE / "validate_gltf.js"), str(path)],
                          capture_output=True, text=True)
    output = done.stdout + (done.stderr or "node завершився з помилкою" if done.returncode else "")
    return [f"glTF-Validator: {line}" for line in output.strip().splitlines()]


def check_outputs(glb_path, usdz_path, surface, dimensions):
    """Re-reads both written files: structure, size and pivot within 1 mm, external validators."""
    problems = validate_glb(glb_path)
    for label, reader, path in (("GLB", glb.read_back, glb_path),
                                ("USDZ", usd.read_back, usdz_path)):
        points, found = reader(path)
        problems += [f"{label}: {p}" for p in found]
        low, high = usd.bounds(points)
        if any(abs(b - a - d) > TOLERANCE for a, b, d in zip(low, high, dimensions)):
            problems.append(f"{label}: габарити відрізняються від очікуваних")
        if any(abs(v) > TOLERANCE for v in usd.pivot(low, high, surface)):
            problems.append(f"{label}: точка опори не в нулі")
    return problems


def convert_model(item, original, staging):
    """Runs in a worker process: (lock entry or None, error lines)."""
    errors = Errors()
    rotate_y = item.get("rotateY", 0)
    work = Path(tempfile.mkdtemp(dir=staging))
    outputs = (("ios", work / "out.usdz"), ("android", work / "out.glb"))
    usdz_path, glb_path = (path for _, path in outputs)
    try:
        model = usd.read(original, rotate_y, item["surface"])
        glb.write(model, glb_path)
        usd.write_usdz(model, usdz_path, work)
        for problem in check_outputs(glb_path, usdz_path, item["surface"], model.dimensions):
            errors.add("E_OUTPUT_INVALID", item["key"], problem)
    except usd.ModelError as e:
        for problem in e.problems:
            errors.add(e.code, item["key"], problem)
    except Exception as e:  # anything the writers trip over is one model's failure, not a crash
        errors.add("E_OUTPUT_INVALID", item["key"], f"{type(e).__name__}: {e}")
    for _, path in outputs:
        if path.exists() and path.stat().st_size > MAX_MODEL_BYTES:
            errors.add("E_FILE_TOO_LARGE", item["key"],
                       f"{path.suffix[1:]} {path.stat().st_size} байтів, ліміт {MAX_MODEL_BYTES}")
    if errors:
        return None, errors
    entry = {"sourceSha256": sha256_file(original), "rotateY": rotate_y, "surface": item["surface"],
             "converterVersion": CONVERTER_VERSION,
             "dimensions": dict(zip(("width", "height", "depth"),
                                    (round(d, 3) for d in model.dimensions)))}
    for platform, path in outputs:
        digest = sha256_file(path)
        entry[platform] = {"sha256": digest, "sizeBytes": path.stat().st_size}
        path.replace(Path(staging) / f"{digest}{path.suffix}")
    return entry, errors


def convert_image(path, original, side, staging):
    errors = Errors()
    data = Path(original).read_bytes()
    kind = usd.image_format(data)
    if not kind:
        errors.add("E_SOURCE_INVALID", path, "не PNG і не JPEG")
        return None, errors
    with Image.open(io.BytesIO(data)) as image:
        if max(image.size) > side:
            image = ImageOps.exif_transpose(image)  # metadata is dropped, orientation is kept
            image.thumbnail((side, side), Image.Resampling.LANCZOS)
            image.info.clear()
            if kind == "jpg" and image.mode != "RGB":
                image = image.convert("RGB")
            out = io.BytesIO()
            image.save(out, "JPEG" if kind == "jpg" else "PNG",
                       **({"quality": 85} if kind == "jpg" else {}))
            data = out.getvalue()
    if len(data) > MAX_IMAGE_BYTES:
        errors.add("E_FILE_TOO_LARGE", path, f"{len(data)} байтів, ліміт {MAX_IMAGE_BYTES}")
        return None, errors
    file = Path(staging) / "image.tmp"
    file.write_bytes(data)
    digest = sha256_file(file)
    file.replace(file.with_name(f"{digest}.{kind}"))
    return {"sourceSha256": sha256_file(original),
            "file": {"sha256": digest, "sizeBytes": len(data),
                     "contentType": "image/png" if kind == "png" else "image/jpeg"}}, errors


def convert_video(path, original, staging):
    errors = Errors()
    data = Path(original).read_bytes()
    if len(data) > MAX_VIDEO_BYTES:
        errors.add("E_FILE_TOO_LARGE", path, f"{len(data)} байтів, ліміт {MAX_VIDEO_BYTES}")
        return None, errors
    try:
        ready = video.prepare(data)
    except video.VideoError as e:
        for problem in e.problems:
            errors.add("E_VIDEO_UNSUPPORTED", path, problem)
        return None, errors
    file = Path(staging) / "video.tmp"
    file.write_bytes(ready)
    try:
        problems = video.output_problems(data, file.read_bytes())
    except video.VideoError as e:
        problems = e.problems
    for problem in problems:
        errors.add("E_OUTPUT_INVALID", path, problem)
    if errors:
        file.unlink()
        return None, errors
    digest = sha256_file(file)
    file.replace(file.with_name(f"{digest}.mp4"))
    return {"sourceSha256": sha256_file(original),
            "file": {"sha256": digest, "sizeBytes": len(ready), "contentType": "video/mp4"}}, errors


def inside_git(path):
    return any((p / ".git").exists() for p in [path, *path.parents])


def run(layout, originals, out, only=None, force=False):
    """Returns (errors, number of converted items); on any error nothing is changed."""
    originals, out = Path(originals), Path(out).resolve()
    if not originals.is_dir():
        raise UsageError(f"немає каталогу оригіналів {originals}")
    if inside_git(out):
        raise UsageError("--out усередині робочої копії git заборонено: репозиторій публічний")
    node_path()
    errors = Errors()
    catalog = source.load(layout.source, errors)
    models = catalog["models"]
    if only:
        models = [m for m in models if m["key"] == only]
        if not models and not errors:
            raise UsageError(f"немає моделі з key '{only}'")
    sides = source.image_paths(catalog)
    # Unpublished models are converted only when asked for by key.
    wanted_models = [m for m in models if m["published"] or only]
    wanted_images = {m["preview"] for m in wanted_models if "preview" in m} if only else set(sides)
    # --only names a model: the guide is left as it is.
    topics = [t for t in catalog["topics"] if t["published"]] if not only else []
    wanted_videos = sorted({t["video"] for t in topics})
    for path in sorted(wanted_images | {m["source"] for m in wanted_models} | set(wanted_videos)):
        if not (originals / path).is_file():
            errors.add("E_SOURCE_MISSING", path, "немає файлу оригіналу")
    if errors:
        return errors, 0

    old = read_lock(layout)
    lock = {"images": {p: e for p, e in old["images"].items() if p in sides or p in wanted_images},
            "models": {m["id"]: old["models"][m["id"]]
                       for m in catalog["models"] if m["id"] in old["models"]},
            "videos": {t["video"]: old["videos"][t["video"]]
                       for t in catalog["topics"] if t["video"] in old["videos"]}}

    def changed(item):
        entry = lock["models"].get(item["id"])
        return not entry or (entry["sourceSha256"], entry["rotateY"], entry["surface"]) != (
            sha256_file(originals / item["source"]), item.get("rotateY", 0), item["surface"])

    todo_models = [m for m in wanted_models if force or changed(m)]
    todo_images = [p for p in sorted(wanted_images)
                   if force or p not in lock["images"]
                   or lock["images"][p]["sourceSha256"] != sha256_file(originals / p)]

    todo_videos = [p for p in wanted_videos
                   if force or p not in lock["videos"]
                   or lock["videos"][p]["sourceSha256"] != sha256_file(originals / p)]

    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out, prefix=".staging-") as staging:
        for path in todo_images:
            entry, found = convert_image(path, originals / path, sides.get(path, 512), staging)
            errors += found
            lock["images"][path] = entry
        for path in todo_videos:
            entry, found = convert_video(path, originals / path, staging)
            errors += found
            lock["videos"][path] = entry
        if todo_models:
            jobs = min(6, os.cpu_count() or 1, len(todo_models))
            with ProcessPoolExecutor(jobs) as pool:
                results = pool.map(convert_model, todo_models,
                                   [str(originals / m["source"]) for m in todo_models],
                                   [staging] * len(todo_models))
                for item, (entry, found) in zip(todo_models, results):
                    errors += found
                    lock["models"][item["id"]] = entry
        if errors:
            return errors, 0
        for file in Path(staging).iterdir():
            if file.is_file():
                file.replace(out / file.name)
    if not lock["videos"] and not (layout.source / "guide.json").is_file():
        del lock["videos"]  # no guide: the lock stays as it was before the guide appeared
    text = dump_json(lock, sort_keys=True)
    if not layout.lock.is_file() or layout.lock.read_text("utf-8") != text:
        layout.lock.parent.mkdir(parents=True, exist_ok=True)
        layout.lock.write_text(text, "utf-8")
    return errors, len(todo_models) + len(todo_images) + len(todo_videos)
