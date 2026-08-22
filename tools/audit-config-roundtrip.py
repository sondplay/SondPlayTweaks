#!/usr/bin/env python3
"""
Every config key that is read must also be written.

WHY THIS IS A BUILD CHECK AND NOT A CODE REVIEW. Cfg rewrites the whole file on load. A key that is
read but never written is therefore ERASED from the file the first time the game starts, and falls
back to the compiled default from then on — silently, and looking exactly like a setting that was
never changed. Whatever the player typed is gone, and the log says nothing.

This is not hypothetical twice over. Up to 0.9.12 the save routine wrote nine of seventeen keys and
eight settings evaporated on every boot; the header of the generated config still explains it. Then
in 0.9.49 cherryBiomeTypesAdd was added with a reader and no writer, and the owner's choice of
biome types was wiped the next time he launched.

Exits non-zero, because unlike the injector audit this cannot be a false positive: a key with a
reader and no writer is always a defect.
"""
import io, re, sys

SRC = 'src/main/java/com/sondplay/tweaks/Cfg.java'
s = io.open(SRC, encoding='utf-8').read()

read = set(re.findall(r'^\s+\w+\s*=\s*(?:bool|str|integer)\(p,\s*"([A-Za-z0-9_]+)"', s, re.M))
written = set(re.findall(r'w\.write\("([A-Za-z0-9_]+)=', s))

missing = sorted(read - written)
orphan = sorted(written - read)

if missing:
    print("  config: %d key(s) are read but never written — the file will erase them on load:"
          % len(missing))
    for k in missing:
        print("          " + k)
if orphan:
    print("  config: %d key(s) are written but never read — they do nothing:" % len(orphan))
    for k in orphan:
        print("          " + k)
if not missing and not orphan:
    print("  config: %d key(s), every one read and written" % len(read))

sys.exit(1 if missing else 0)
