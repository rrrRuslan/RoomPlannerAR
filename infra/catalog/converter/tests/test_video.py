"""Guide videos: the checks of the original and the move of `moov`. Standard library only."""

import struct
import unittest

import description  # noqa: F401  (adds the converter to sys.path)
import mp4

import video  # noqa: E402

EMPTY_BOXES = {"mvex": mp4.box(b"mvex"), "cmov": mp4.box(b"cmov"),
               "xyz": mp4.box(b"udta", mp4.box(b"\xa9xyz", b"+50+030/")),
               "loci": mp4.box(b"udta", mp4.box(b"loci")),
               "ilst": mp4.box(b"udta", mp4.full(b"meta", mp4.full(b"hdlr", bytes(20)),
                                                 mp4.box(b"ilst", mp4.box(b"\xa9xyz")))),
               "iso6709": mp4.box(b"meta", mp4.full(b"hdlr", bytes(20)), mp4.box(
                   b"keys", bytes(8), b"com.apple.quicktime.location.ISO6709"))}


class VideoTest(unittest.TestCase):
    def pointed(self, data):
        """Bytes that every chunk offset points at, in the order of the tables."""
        top = {kind: (payload, stop) for kind, _, payload, stop in video.boxes(data, 0, len(data))}
        return [data[v:v + 16] for _, _, v in video.chunk_offsets(data, *top[b"moov"])]

    def test_skeleton_converter_moovMovesToTheFrontAndOffsetsFollow(self):
        for wide in (False, True):
            for large in (False, True):
                with self.subTest(co64=wide, large_mdat=large):
                    original, chunks = mp4.mp4(wide=wide, large_mdat=large)
                    ready = video.prepare(original)
                    kinds = [kind for kind, *_ in video.boxes(ready, 0, len(ready))]
                    self.assertEqual(kinds, [b"ftyp", b"moov", b"free", b"mdat"])
                    self.assertEqual(len(ready), len(original))
                    self.assertEqual(self.pointed(ready), chunks[0::2] + chunks[1::2])
                    self.assertEqual(video.output_problems(original, ready), [])
                    self.assertEqual(video.prepare(original), ready)

    def test_skeleton_converter_moovAlreadyInFrontIsCopiedByteForByte(self):
        for large in (False, True):
            with self.subTest(large_mdat=large):
                original, _ = mp4.mp4(moov_first=True, large_mdat=large)
                self.assertEqual(video.prepare(original), original)

    def test_skeleton_converter_videoWithoutSoundIsAccepted(self):
        video.prepare(mp4.mp4(tracks=(b"vide",))[0])

    def test_skeleton_converter_everyVideoRequirementIsChecked(self):
        good = mp4.mp4()[0]
        ftyp = good[:struct.unpack_from(">I", good)[0]]
        moov = good[good.index(b"moov") - 4:]
        cases = {
            "not an mp4": good[len(ftyp):],
            "two moov": good + moov,
            "no mdat": ftyp + moov,
            "size 0": ftyp + bytes(4) + b"free" + good[len(ftyp):],
            "cut off": good[:-3],
            "moof": good + mp4.box(b"moof"),
            **{name: mp4.mp4(moov_extra=extra)[0] for name, extra in EMPTY_BOXES.items()},
            "encv": mp4.mp4(video=mp4.video_entry(b"encv"))[0],
            "enca": mp4.mp4(audio=mp4.audio_entry(b"enca"))[0],
            "hevc": mp4.mp4(video=mp4.video_entry(b"hvc1"))[0],
            "profile": mp4.mp4(video=mp4.video_entry(profile=110))[0],
            "level": mp4.mp4(video=mp4.video_entry(level=42))[0],
            "rotation": mp4.mp4(matrix=mp4.ROTATED)[0],
            "no video": mp4.mp4(tracks=(b"soun",))[0],
            "two videos": mp4.mp4(tracks=(b"vide", b"vide"))[0],
            "sound codec": mp4.mp4(audio=mp4.audio_entry(b"ac-3"))[0],
            "he-aac": mp4.mp4(audio=mp4.audio_entry(object_type=5))[0],
            "two sounds": mp4.mp4(tracks=(b"vide", b"soun", b"soun"))[0],
            "text track": mp4.mp4(tracks=(b"vide", b"text"))[0],
            "saio": mp4.mp4(stbl_extra=mp4.full(b"saio", bytes(4)))[0],
            "iloc": mp4.mp4(moov_extra=mp4.full(b"meta", mp4.full(b"hdlr", bytes(20)),
                                                mp4.full(b"iloc")))[0],
            "offset outside mdat": good.replace(
                struct.pack(">I", good.index(b"mdat") + 4), struct.pack(">I", 4)),
        }
        for name, data in cases.items():
            with self.subTest(name), self.assertRaises(video.VideoError):
                video.prepare(data)

    def test_skeleton_converter_outputThatPointsElsewhereIsReported(self):
        original, _ = mp4.mp4()
        moved_without_offsets = video.faststart(original)
        top = list(video.boxes(original, 0, len(original)))
        parts = {kind: original[start:stop] for kind, start, _, stop in top}
        unpatched = parts[b"ftyp"] + parts[b"moov"] + parts[b"free"] + parts[b"mdat"]
        self.assertEqual(video.output_problems(original, moved_without_offsets), [])
        self.assertIn("зміщення", " ".join(video.output_problems(original, unpatched)))
        self.assertIn("moov не перед mdat", video.output_problems(original, original))
        changed = moved_without_offsets.replace(b"a" * 16, b"z" * 16)
        self.assertIn("вміст mdat змінився", video.output_problems(original, changed))


if __name__ == "__main__":
    unittest.main()
