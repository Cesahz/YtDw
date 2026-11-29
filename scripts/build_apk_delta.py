#!/usr/bin/env python3
"""
Genera un parche binario delta en formato YTDWDLT1 (comprimido con GZIP) entre un APK base
y un APK destino firmado, preservando bit a bit el APK final y su firma APK Signature Scheme v2/v3.
Solo usa la librería estándar de Python 3.
"""

import gzip
import hashlib
import struct
import sys

MAGIC = b"YTDWDLT1"
OP_EOF = 0
OP_COPY = 1
OP_LITERAL = 2
BLOCK_SIZE = 4096


def build_delta(base_path: str, target_path: str, out_path: str) -> None:
    with open(base_path, "rb") as f:
        base = f.read()
    with open(target_path, "rb") as f:
        target = f.read()

    base_hash = hashlib.sha256(base).digest()
    target_hash = hashlib.sha256(target).digest()

    # Indexar bloques alineados de BLOCK_SIZE bytes del APK base por prefijo de 32 bytes (O(1) sin hashing por byte)
    index: dict[bytes, list[int]] = {}
    base_len = len(base)
    key_len = 32
    for pos in range(0, base_len - BLOCK_SIZE + 1, BLOCK_SIZE):
        key = base[pos : pos + key_len]
        bucket = index.get(key)
        if bucket is None:
            index[key] = [pos]
        elif len(bucket) < 4:
            bucket.append(pos)

    target_len = len(target)
    copied_bytes = 0
    literal_bytes = 0

    with gzip.open(out_path, "wb", compresslevel=6) as out:
        out.write(MAGIC)
        out.write(base_hash)
        out.write(target_hash)
        out.write(struct.pack(">Q", target_len))

        lit_start = 0
        cursor = 0

        def flush_literal(end_pos: int) -> None:
            nonlocal lit_start, literal_bytes
            length = end_pos - lit_start
            if length > 0:
                out.write(struct.pack(">BI", OP_LITERAL, length))
                out.write(target[lit_start:end_pos])
                literal_bytes += length
            lit_start = end_pos

        while cursor + BLOCK_SIZE <= target_len:
            candidates = index.get(target[cursor : cursor + key_len])
            matched_base = -1
            if candidates:
                window = target[cursor : cursor + BLOCK_SIZE]
                for b_off in candidates:
                    if base[b_off : b_off + BLOCK_SIZE] == window:
                        matched_base = b_off
                        break

            if matched_base >= 0:
                # Extender hacia atrás hasta lit_start para alinear exactamente el borde de archivos desplazados
                back = 0
                max_back = min(cursor - lit_start, matched_base)
                while back < max_back and base[matched_base - back - 1] == target[cursor - back - 1]:
                    back += 1
                match_t = cursor - back
                match_b = matched_base - back
                flush_literal(match_t)

                # Extender la coincidencia hacia adelante en pasos rápidos de 4 KB y luego byte a byte
                match_len = BLOCK_SIZE + back
                step = BLOCK_SIZE
                while (
                    match_t + match_len + step <= target_len
                    and match_b + match_len + step <= base_len
                    and base[match_b + match_len : match_b + match_len + step]
                    == target[match_t + match_len : match_t + match_len + step]
                ):
                    match_len += step
                while (
                    match_t + match_len < target_len
                    and match_b + match_len < base_len
                    and base[match_b + match_len] == target[match_t + match_len]
                ):
                    match_len += 1

                out.write(struct.pack(">BQI", OP_COPY, match_b, match_len))
                copied_bytes += match_len
                cursor = match_t + match_len
                lit_start = cursor
            else:
                cursor += 1

        flush_literal(target_len)
        out.write(struct.pack(">B", OP_EOF))

    import os
    patch_size = os.path.getsize(out_path)
    print(
        f"Delta generado: {out_path} ({patch_size / (1024 * 1024):.2f} MB) | "
        f"reutilizado={copied_bytes / (1024 * 1024):.2f} MB, nuevo={literal_bytes / (1024 * 1024):.2f} MB"
    )


if __name__ == "__main__":
    if len(sys.argv) != 4:
        print("Uso: build_apk_delta.py <base.apk> <target.apk> <out.ydelta>", file=sys.stderr)
        sys.exit(2)
    build_delta(sys.argv[1], sys.argv[2], sys.argv[3])
