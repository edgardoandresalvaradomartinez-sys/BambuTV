#!/usr/bin/env python3
"""Alinea a 4 bytes (4096 para .so) los archivos sin comprimir de un APK, como zipalign."""
import sys, zipfile
src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
zout = zipfile.ZipFile(dst, "w")
for info in zin.infolist():
    data = zin.read(info.filename)
    ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
    ni.compress_type = info.compress_type
    ni.external_attr = info.external_attr
    ni.create_system = info.create_system
    if info.compress_type == zipfile.ZIP_STORED:
        align = 4096 if info.filename.endswith(".so") else 4
        name_len = len(info.filename.encode("utf-8"))
        offset = zout.fp.tell()
        hdr_end = offset + 30 + name_len
        pad = (align - (hdr_end % align)) % align
        ni.extra = b"\x00" * pad
    zout.writestr(ni, data)
zout.close()
# verificación
z = zipfile.ZipFile(dst)
bad = []
with open(dst, "rb") as f:
    for i in z.infolist():
        if i.compress_type == zipfile.ZIP_STORED:
            f.seek(i.header_offset)
            h = f.read(30)
            n = int.from_bytes(h[26:28], "little"); e = int.from_bytes(h[28:30], "little")
            start = i.header_offset + 30 + n + e
            if start % (4096 if i.filename.endswith(".so") else 4): bad.append(i.filename)
print("alineado OK" if not bad else "SIN ALINEAR: %s" % bad)
