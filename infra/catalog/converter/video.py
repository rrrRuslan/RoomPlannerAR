"""Guide videos: checks an MP4 and moves `moov` in front of the media data. Nothing is re-encoded.

Specification: contracts/catalog/README.md, section 3, "Відео". Standard library only.
"""

import struct

CONTAINERS = {b"moov", b"trak", b"mdia", b"minf", b"stbl", b"udta", b"edts", b"dinf", b"ilst"}
PROFILES = (66, 77, 100)  # Baseline, Main, High
MAX_LEVEL = 41
IDENTITY = (0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000)
LOCATION_KEY = b"com.apple.quicktime.location.ISO6709"


class VideoError(Exception):
    def __init__(self, problems):
        super().__init__("; ".join(problems))
        self.problems = problems


def boxes(data, start, end):
    """(type, start, payload start, end) of the boxes that exactly cover data[start:end]."""
    while start < end:
        if end - start < 8:
            raise VideoError(["пошкоджений файл: обрізаний блок"])
        size, kind = struct.unpack_from(">I4s", data, start)
        header = 8
        if size == 1 and end - start >= 16:
            size, header = struct.unpack_from(">Q", data, start + 8)[0], 16
        if size < header or start + size > end:  # size 0, "up to the end", is refused too
            raise VideoError([f"пошкоджений файл: розмір блоку {kind.decode('latin1')!r}"])
        yield kind, start, start + header, start + size
        start += size


def walk(data, start, end):
    """Every box below data[start:end] as (path of types, payload start, end)."""
    for kind, _, payload, stop in boxes(data, start, end):
        yield (kind,), payload, stop
        if kind == b"meta":  # MP4 has a version field here, QuickTime does not
            payload += 0 if data[payload + 4:payload + 8] == b"hdlr" else 4
        if kind in CONTAINERS or kind == b"meta":
            for path, inner, inner_stop in walk(data, payload, stop):
                yield (kind, *path), inner, inner_stop


def chunk_offsets(data, start, end):
    """(position in the file, width, value) of every entry of all stco and co64 below."""
    for path, payload, stop in walk(data, start, end):
        if path[-1] in (b"stco", b"co64"):
            width = 4 if path[-1] == b"stco" else 8
            count = struct.unpack_from(">I", data, payload + 4)[0]
            if payload + 8 + count * width > stop:
                raise VideoError(["пошкоджений файл: таблиця зміщень"])
            for at in range(payload + 8, payload + 8 + count * width, width):
                yield at, width, int.from_bytes(data[at:at + width], "big")


def _descriptor(data, at, tag):
    """Payload start of an MPEG-4 descriptor that must have the given tag."""
    if data[at] != tag:
        raise VideoError(["звук: пошкоджений esds"])
    at += 1
    while data[at] & 0x80:
        at += 1
    return at + 1


def _audio_object_type(data, payload, stop):
    at = _descriptor(data, payload + 4, 0x03)
    flags = data[at + 2]
    at += 3 + (2 if flags & 0x80 else 0)
    if flags & 0x40:
        at += 1 + data[at]
    at += 2 if flags & 0x20 else 0
    at = _descriptor(data, at, 0x04)
    if data[at] != 0x40 or at + 13 >= stop:  # 0x40: MPEG-4 audio
        return None
    return data[_descriptor(data, at + 13, 0x05)] >> 3


def _sample_entries(data, track):
    """(codec, payload start, end) of the stsd entries of a track."""
    for path, payload, stop in track:
        if path[-1] == b"stsd":
            for kind, _, inner, inner_stop in boxes(data, payload + 8, stop):
                yield kind, inner, inner_stop


def _check_video(data, track, entries):
    problems = []
    for path, payload, _ in track:
        if path == (b"tkhd",):
            at = payload + (40 if data[payload] == 0 else 52)
            if struct.unpack_from(">9i", data, at) != IDENTITY:
                problems.append("поворот у метаданих")
    for codec, payload, stop in entries:
        if codec != b"avc1":
            problems.append(f"кодек {codec.decode('latin1')}")
            continue
        config = [inner for kind, _, inner, _ in boxes(data, payload + 78, stop) if kind == b"avcC"]
        if not config:
            problems.append("немає avcC")
            continue
        profile, level = data[config[0] + 1], data[config[0] + 3]
        if profile not in PROFILES:
            problems.append(f"профіль H.264 {profile}")
        if level > MAX_LEVEL:
            problems.append(f"рівень H.264 {level / 10}")
    return problems


def _check_audio(data, entries):
    problems = []
    for codec, payload, stop in entries:
        if codec != b"mp4a":
            problems.append(f"звуковий кодек {codec.decode('latin1')}")
            continue
        version = struct.unpack_from(">H", data, payload + 8)[0]
        skip = {0: 28, 1: 44}.get(version)
        config = [(inner, end) for kind, _, inner, end in boxes(data, payload + skip, stop)
                  if kind == b"esds"] if skip else []
        object_type = _audio_object_type(data, *config[0]) if config else None
        if object_type != 2:
            problems.append(f"звук не AAC-LC (тип обʼєкта {object_type})")
    return problems


def _problems(data):
    top = list(boxes(data, 0, len(data)))
    kinds = [kind for kind, *_ in top]
    if kinds[:1] != [b"ftyp"] or kinds.count(b"moov") != 1 or b"mdat" not in kinds:
        return ["не MP4: потрібні ftyp першим блоком, один moov і mdat"]
    moov = next(box for box in top if box[0] == b"moov")
    inside = list(walk(data, moov[2], moov[3]))
    found = {path[-1] for path, _, _ in inside}
    problems = []
    if b"moof" in kinds or b"mvex" in found:
        problems.append("фрагментований файл")
    if b"cmov" in found:
        problems.append("стиснутий moov")
    if found & {b"\xa9xyz", b"loci"} or LOCATION_KEY in data[moov[2]:moov[3]]:
        problems.append("геодані")

    handlers = []
    for kind, _, payload, stop in boxes(data, moov[2], moov[3]):
        if kind != b"trak":
            continue
        track = list(walk(data, payload, stop))
        handler = next((data[at + 8:at + 12] for path, at, _ in track
                        if path == (b"mdia", b"hdlr")), b"")
        handlers.append(handler)
        entries = list(_sample_entries(data, track))
        if {codec for codec, *_ in entries} & {b"encv", b"enca"}:
            problems.append("шифрування")
        elif handler == b"vide":
            problems += _check_video(data, track, entries)
        elif handler == b"soun":
            problems += _check_audio(data, entries)
        else:
            problems.append(f"зайва доріжка {handler.decode('latin1')!r}")
    if handlers.count(b"vide") != 1:
        problems.append(f"відеодоріжок {handlers.count(b'vide')}, потрібна одна")
    if handlers.count(b"soun") > 1:
        problems.append("більше однієї звукової доріжки")

    media = [(payload, stop) for kind, _, payload, stop in top if kind == b"mdat"]
    if any(not any(low <= value < high for low, high in media)
           for _, _, value in chunk_offsets(data, moov[2], moov[3])):
        problems.append("зміщення вказує поза mdat")
    first_media = next(start for kind, start, *_ in top if kind == b"mdat")
    if moov[1] > first_media and found & {b"iloc", b"saio"}:
        problems.append("moov з абсолютними зміщеннями iloc чи saio не переставляється")
    return list(dict.fromkeys(problems))


def faststart(data):
    """The same file with `moov` before the first `mdat`; only chunk offsets are rewritten."""
    top = list(boxes(data, 0, len(data)))
    moov = next(box for box in top if box[0] == b"moov")
    if moov[1] < next(start for kind, start, *_ in top if kind == b"mdat"):
        return data
    _, start, payload, stop = moov
    moved = bytearray(data[start:stop])
    for at, width, value in chunk_offsets(data, payload, stop):
        if value < start:
            moved[at - start:at - start + width] = (value + len(moved)).to_bytes(width, "big")
    first, *rest = [data[box[1]:box[3]] for box in top if box[0] != b"moov"]
    return first + bytes(moved) + b"".join(rest)


def output_problems(original, output):
    """Re-reads the written file and compares it with the original."""
    if len(output) != len(original):
        return ["розмір відрізняється від оригіналу"]

    def layout(data):
        top = list(boxes(data, 0, len(data)))
        media = [(payload, stop) for kind, _, payload, stop in top if kind == b"mdat"]
        moov = next(box for box in top if box[0] == b"moov")
        # Every offset as (which mdat, position inside it).
        offsets = [next(((i, value - low) for i, (low, high) in enumerate(media)
                         if low <= value < high), None)
                   for _, _, value in chunk_offsets(data, moov[2], moov[3])]
        return moov[1] < media[0][0], [data[low:high] for low, high in media], offsets

    _, media, offsets = layout(original)
    in_front, written_media, written_offsets = layout(output)
    problems = [] if in_front else ["moov не перед mdat"]
    if written_media != media:
        problems.append("вміст mdat змінився")
    if written_offsets != offsets:
        problems.append("зміщення stco чи co64 вказують не на ті самі байти")
    return problems


def prepare(data):
    """Bytes of the ready file, or VideoError naming everything that is wrong with the original."""
    try:
        problems = _problems(data)
        if not problems:
            return faststart(data)
    except (struct.error, IndexError) as e:  # a box shorter than its fields
        raise VideoError(["пошкоджений файл"]) from e
    raise VideoError(problems)
