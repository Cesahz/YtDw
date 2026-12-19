#!/usr/bin/env python3
"""Unit tests for build_apk_delta.py using only the Python standard library."""

import gzip
import os
import random
import struct
import sys
import tempfile
import unittest

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from build_apk_delta import BLOCK_SIZE, MAGIC, OP_COPY, OP_EOF, OP_LITERAL, build_delta, verify_delta


def _inspect_delta_ops(patch_path: str) -> tuple[int, int, int, int]:
    """Returns (copy_ops, copy_bytes, literal_ops, literal_bytes) from a .ydelta file."""
    copy_ops = 0
    copy_bytes = 0
    literal_ops = 0
    literal_bytes = 0

    with gzip.open(patch_path, "rb") as inp:
        magic = inp.read(len(MAGIC))
        if magic != MAGIC:
            raise ValueError("Invalid delta header")
        inp.read(32)  # base sha256
        inp.read(32)  # target sha256
        inp.read(8)   # target len

        while True:
            op_raw = inp.read(1)
            if not op_raw:
                raise ValueError("Unexpected EOF in delta stream")
            op = op_raw[0]
            if op == OP_EOF:
                break
            if op == OP_COPY:
                _offset, length = struct.unpack(">QI", inp.read(12))
                copy_ops += 1
                copy_bytes += length
            elif op == OP_LITERAL:
                length = struct.unpack(">I", inp.read(4))[0]
                inp.read(length)
                literal_ops += 1
                literal_bytes += length
            else:
                raise ValueError(f"Unknown opcode: {op}")

    return copy_ops, copy_bytes, literal_ops, literal_bytes


def _pseudo_random_bytes(seed: int, size: int) -> bytes:
    rng = random.Random(seed)
    return bytes(rng.getrandbits(8) for _ in range(size))


class BuildApkDeltaTest(unittest.TestCase):

    def _write_file(self, directory: str, name: str, data: bytes) -> str:
        path = os.path.join(directory, name)
        with open(path, "wb") as f:
            f.write(data)
        return path

    def test_identical_multiblock_payloads_use_pure_copy(self) -> None:
        size = 32 * 1024
        payload = _pseudo_random_bytes(101, size)
        with tempfile.TemporaryDirectory() as tmp:
            base = self._write_file(tmp, "base.apk", payload)
            target = self._write_file(tmp, "target.apk", payload)
            patch = os.path.join(tmp, "patch.ydelta")

            build_delta(base, target, patch)
            verify_delta(base, patch, target)

            copy_ops, copy_bytes, lit_ops, lit_bytes = _inspect_delta_ops(patch)
            self.assertGreater(copy_ops, 0)
            self.assertEqual(copy_bytes, size)
            self.assertEqual(lit_ops, 0)
            self.assertEqual(lit_bytes, 0)
            self.assertLess(os.path.getsize(patch), 1024)

    def test_shifted_alignment_payloads_round_trip(self) -> None:
        base_data = _pseudo_random_bytes(202, 48 * 1024)
        inserted_prefix = _pseudo_random_bytes(203, 137)
        forward_shifted_target = inserted_prefix + base_data
        backward_shifted_target = base_data[137:]

        with tempfile.TemporaryDirectory() as tmp:
            base = self._write_file(tmp, "base.apk", base_data)

            # Forward shift: 137 bytes inserted at offset 0
            fwd_target = self._write_file(tmp, "fwd_target.apk", forward_shifted_target)
            fwd_patch = os.path.join(tmp, "fwd.ydelta")
            build_delta(base, fwd_target, fwd_patch)
            verify_delta(base, fwd_patch, fwd_target)

            copy_ops, copy_bytes, lit_ops, lit_bytes = _inspect_delta_ops(fwd_patch)
            self.assertGreater(copy_ops, 0)
            self.assertEqual(copy_bytes, len(base_data))
            self.assertEqual(lit_ops, 1)
            self.assertEqual(lit_bytes, 137)

            # Backward shift: 137 bytes removed at offset 0 exercises backward block extension
            bwd_target = self._write_file(tmp, "bwd_target.apk", backward_shifted_target)
            bwd_patch = os.path.join(tmp, "bwd.ydelta")
            build_delta(base, bwd_target, bwd_patch)
            verify_delta(base, bwd_patch, bwd_target)

            copy_ops, copy_bytes, lit_ops, lit_bytes = _inspect_delta_ops(bwd_patch)
            self.assertGreater(copy_ops, 0)
            self.assertEqual(copy_bytes, len(backward_shifted_target))
            self.assertEqual(lit_ops, 0)
            self.assertEqual(lit_bytes, 0)

    def test_middle_edits_and_appended_tail_bytes(self) -> None:
        base_data = _pseudo_random_bytes(303, 64 * 1024)
        edit_offset = 20 * 1024 + 55
        replacement = _pseudo_random_bytes(304, 1500)
        tail = _pseudo_random_bytes(305, 513)
        target_data = (
            base_data[:edit_offset]
            + replacement
            + base_data[edit_offset + len(replacement) :]
            + tail
        )

        with tempfile.TemporaryDirectory() as tmp:
            base = self._write_file(tmp, "base.apk", base_data)
            target = self._write_file(tmp, "target.apk", target_data)
            patch = os.path.join(tmp, "patch.ydelta")

            build_delta(base, target, patch)
            verify_delta(base, patch, target)

            copy_ops, copy_bytes, lit_ops, lit_bytes = _inspect_delta_ops(patch)
            self.assertGreater(copy_ops, 0)
            self.assertGreater(lit_ops, 0)
            self.assertEqual(copy_bytes + lit_bytes, len(target_data))
            self.assertGreaterEqual(copy_bytes, 56 * 1024)

    def test_small_payload_below_block_size_uses_pure_literal(self) -> None:
        self.assertLess(1024, BLOCK_SIZE)
        base_data = _pseudo_random_bytes(404, 1024)
        target_data = _pseudo_random_bytes(405, 1500)

        with tempfile.TemporaryDirectory() as tmp:
            base = self._write_file(tmp, "base.apk", base_data)
            target = self._write_file(tmp, "target.apk", target_data)
            patch = os.path.join(tmp, "patch.ydelta")

            build_delta(base, target, patch)
            verify_delta(base, patch, target)

            copy_ops, copy_bytes, lit_ops, lit_bytes = _inspect_delta_ops(patch)
            self.assertEqual(copy_ops, 0)
            self.assertEqual(copy_bytes, 0)
            self.assertEqual(lit_ops, 1)
            self.assertEqual(lit_bytes, len(target_data))

    def test_negative_integrity_checks(self) -> None:
        base_data = _pseudo_random_bytes(505, 16 * 1024)
        target_data = _pseudo_random_bytes(506, 16 * 1024)
        wrong_data = _pseudo_random_bytes(507, 16 * 1024)

        with tempfile.TemporaryDirectory() as tmp:
            base = self._write_file(tmp, "base.apk", base_data)
            target = self._write_file(tmp, "target.apk", target_data)
            wrong = self._write_file(tmp, "wrong.apk", wrong_data)
            patch = os.path.join(tmp, "patch.ydelta")
            build_delta(base, target, patch)

            with self.assertRaisesRegex(ValueError, "Base APK SHA-256 mismatch"):
                verify_delta(wrong, patch, target)

            with self.assertRaisesRegex(ValueError, "Target SHA-256 mismatch"):
                verify_delta(base, patch, wrong)

            with gzip.open(patch, "rb") as inp:
                raw_stream = inp.read()

            bad_magic_patch = os.path.join(tmp, "bad_magic.ydelta")
            with gzip.open(bad_magic_patch, "wb") as out:
                out.write(b"BADMAGIC" + raw_stream[len(MAGIC) :])
            with self.assertRaisesRegex(ValueError, "Invalid delta header"):
                verify_delta(base, bad_magic_patch, target)

            truncated_patch = os.path.join(tmp, "truncated.ydelta")
            with gzip.open(truncated_patch, "wb") as out:
                out.write(raw_stream[:-16])
            with self.assertRaises((ValueError, EOFError)):
                verify_delta(base, truncated_patch, target)


if __name__ == "__main__":
    unittest.main()
