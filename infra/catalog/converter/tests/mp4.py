"""Synthetic MP4 files: only the boxes and fields the converter reads, no real codec data."""

import struct

IDENTITY = (0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000)
ROTATED = (0, 0x10000, 0, -0x10000, 0, 0, 0, 0, 0x40000000)


def box(kind, *parts):
    payload = b"".join(parts)
    return struct.pack(">I4s", 8 + len(payload), kind) + payload


def full(kind, *parts):
    return box(kind, bytes(4), *parts)


def descriptor(tag, payload):
    return bytes([tag, 0x80, 0x80, 0x80, len(payload)]) + payload


def video_entry(codec=b"avc1", profile=100, level=30):
    return box(codec, bytes(78), box(b"avcC", bytes([1, profile, 0, level])))


def audio_entry(codec=b"mp4a", object_type=2):
    config = descriptor(0x04, bytes([0x40, 0x15]) + bytes(11)
                        + descriptor(0x05, bytes([object_type << 3, 0x10])))
    return box(codec, bytes(28), full(b"esds", descriptor(0x03, bytes(3) + config)))


def track(handler, entry, offsets, wide=False, matrix=IDENTITY, extra=b""):
    table = full(b"co64" if wide else b"stco", struct.pack(">I", len(offsets)),
                 *(struct.pack(">Q" if wide else ">I", o) for o in offsets))
    stbl = box(b"stbl", full(b"stsd", struct.pack(">I", 1), entry), table, extra)
    media = box(b"mdia", full(b"hdlr", bytes(4), handler, bytes(13)), box(b"minf", stbl))
    return box(b"trak", full(b"tkhd", bytes(36), struct.pack(">9i", *matrix), bytes(8)), media)


def mp4(moov_first=False, wide=False, large_mdat=False, video=None, audio=None, matrix=IDENTITY,
        tracks=(b"vide", b"soun"), moov_extra=b"", stbl_extra=b"", media=b"abcd"):
    """(file bytes, the four chunks of mdat). Tracks take the chunks in turns."""
    chunks = [bytes([letter]) * 16 for letter in media]
    entries = {b"vide": video or video_entry(), b"soun": audio or audio_entry()}

    def moov(offsets):
        traks = [track(handler, entries.get(handler, audio_entry()),
                       offsets[number % 2::2], wide, matrix if handler == b"vide" else IDENTITY,
                       stbl_extra)
                 for number, handler in enumerate(tracks)]
        return box(b"moov", full(b"mvhd", bytes(96)), *traks, moov_extra)

    payload = b"".join(chunks)
    mdat = struct.pack(">I4sQ", 1, b"mdat", 16 + len(payload)) + payload if large_mdat \
        else box(b"mdat", payload)
    head = box(b"ftyp", b"isom", bytes(4), b"isomavc1") + box(b"free")
    before = len(head) + (len(moov([0] * 4)) if moov_first else 0) + len(mdat) - len(payload)
    offsets = [before + 16 * i for i in range(4)]
    parts = [head, moov(offsets), mdat] if moov_first else [head, mdat, moov(offsets)]
    return b"".join(parts), chunks
