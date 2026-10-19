#!/usr/bin/env python3
"""Merge pipelines.manifest files (runtime/src/nvn/nvn_pipeline_warm.cpp) into one, without duplicate records.

  python tools/merge_manifests.py out.manifest in1.manifest in2.manifest ...

Format: a 16-byte header (magic "NXPLMF1\\0", u32 key_size, u32 record_size) then fixed-size records (two 16-character
shader hashes and the PipelineKey bytes). Inputs with another layout are skipped. The result is what the APK bundles
(assets/pipelines.manifest, copied to the data folder on the first run if there is none): a pipeline recorded on any
device or on the PC is built ahead on every other device. Derived from the game: private/ only, never in git.
"""
import struct
import sys

MAGIC = b'NXPLMF1\0'


def read(path):
    b = open(path, 'rb').read()
    if len(b) < 16 or b[:8] != MAGIC:
        return None, []
    key, rec = struct.unpack('<II', b[8:16])
    return (key, rec), [b[16 + i:16 + i + rec] for i in range(0, len(b) - 16 - rec + 1, rec)]


def main():
    out, ins = sys.argv[1], sys.argv[2:]
    layout, seen, records = None, set(), []
    for p in ins:
        l, recs = read(p)
        if l is None or (layout and l != layout):
            print(f'{p}: skipped (not a manifest of this layout)')
            continue
        layout = l
        new = 0
        for r in recs:
            if r not in seen:
                seen.add(r), records.append(r)
                new += 1
        print(f'{p}: {len(recs)} records, {new} new')
    with open(out, 'wb') as f:
        f.write(MAGIC + struct.pack('<II', *layout))
        for r in records:
            f.write(r)
    print(f'{out}: {len(records)} records')


if __name__ == '__main__':
    main()
