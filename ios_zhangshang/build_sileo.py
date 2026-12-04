#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Build a rootless (iphoneos-arm64) Sileo/Cydia APT repo for 掌上求生.

v3: bundles ElleKit (Provides: mobilesubstrate) so Sileo can satisfy the
AppSync dependency chain automatically when installing 掌上求生.
"""
import os, io, gzip, lzma, tarfile, hashlib, time, shutil
from email.utils import formatdate

ROOT = os.path.dirname(os.path.abspath(__file__))
APP_SRC = "/tmp/zss_check/Payload/ZhangshangSheng.app"
REPO = os.path.join(ROOT, "sileo_repo")
DEBDIR = os.path.join(REPO, "debs")

PKG = "com.kos.zss.ios"
VER = "2.0"
ARCH = "iphoneos-arm64"
DEBNAME = f"{PKG}_{VER}_{ARCH}.deb"

NAME = "掌上求生"
DESC_SHORT = "账号管理工具 · 真服 8.148.81.243"
DESC_LONG = "iOS 版掌上求生账号管理工具，连接真服 8.148.81.243。"

# cached upstream debs (downloaded earlier)
ELLEKIT_SRC = "/tmp/deps/ElleKit.deb"
APPSYNC_SRC = "/tmp/deps/AppSync.deb"

os.makedirs(DEBDIR, exist_ok=True)


def make_tar_gz(entries):
    """entries: list of (arcname, source_path_or_bytes, mode, is_dir)"""
    raw = io.BytesIO()
    with tarfile.open(fileobj=raw, mode="w") as tf:
        for arcname, src, mode, is_dir in entries:
            ti = tarfile.TarInfo(arcname)
            ti.uid = 0; ti.gid = 0; ti.uname = "root"; ti.gname = "root"
            ti.mtime = 0
            if is_dir:
                ti.type = tarfile.DIRTYPE
                ti.mode = 0o755
                tf.addfile(ti)
            else:
                data = src if isinstance(src, bytes) else open(src, "rb").read()
                ti.type = tarfile.REGTYPE
                ti.mode = mode
                ti.size = len(data)
                tf.addfile(ti, io.BytesIO(data))
    raw.seek(0)
    return gzip.compress(raw.getvalue(), mtime=0)


def read_control_from_deb(path):
    """Extract the control file text from an arbitrary .deb (gz/xz data)."""
    d = open(path, "rb").read()
    assert d[:8] == b"!<arch>\n", "not a deb"
    off = 8
    while off < len(d):
        h = d[off:off+60]
        name = h[:16].decode(errors="ignore").rstrip()
        size = int(h[48:58].decode().strip())
        body = d[off+60:off+60+size]
        if name.startswith("control"):
            raw = body
            for dec in (gzip.decompress, lzma.decompress):
                try:
                    raw = dec(body); break
                except Exception:
                    pass
            with tarfile.open(fileobj=io.BytesIO(raw)) as tf:
                for m in tf.getmembers():
                    if m.name.lstrip("./").endswith("control"):
                        return tf.extractfile(m).read().decode("utf-8")
        off += 60 + size + (size % 2)
    raise RuntimeError("no control found: " + path)


def summarize(deb_bytes):
    return {
        "md5": hashlib.md5(deb_bytes).hexdigest(),
        "sha256": hashlib.sha256(deb_bytes).hexdigest(),
        "size": len(deb_bytes),
    }


# ---------- 1) build 掌上求生 deb ----------
control = f"""Package: {PKG}
Version: {VER}
Architecture: {ARCH}
Maintainer: KOS <kos@example.com>
Author: KOS
Section: Applications
Priority: optional
Depends: mobilesubstrate (>= 0.9.5100)
Name: {NAME}
Description: {DESC_SHORT}
 {DESC_LONG}
Homepage: https://mctop.top/sidestore/
"""

postinst = """#!/bin/sh
UICACHE=""
for p in /var/jb/usr/bin/uicache /usr/bin/uicache; do
  [ -x "$p" ] && UICACHE="$p" && break
done
if [ -n "$UICACHE" ]; then
  "$UICACHE" -p /var/jb/Applications/ZhangshangSheng.app >/dev/null 2>&1 || "$UICACHE" -r >/dev/null 2>&1 || true
fi
exit 0
"""

control_tar = make_tar_gz([
    ("./control", control.encode(), 0o644, False),
    ("./postinst", postinst.encode(), 0o755, False),
])

data_entries = [
    ("./Applications", b"", 0o755, True),
    ("./Applications/ZhangshangSheng.app", b"", 0o755, True),
]
for dirpath, dirnames, filenames in os.walk(APP_SRC):
    rel = os.path.relpath(dirpath, APP_SRC)
    for f in filenames:
        full = os.path.join(dirpath, f)
        arc = "./Applications/ZhangshangSheng.app/" + (rel + "/" if rel != "." else "") + f
        data_entries.append((arc, full, 0o755 if f == "ZhangshangSheng" else 0o644, False))
data_tar = make_tar_gz(data_entries)


def ar_header(name, size, mode=0o100644):
    h = (name + "/").ljust(16)
    h += "0".ljust(12)
    h += "0".ljust(6)
    h += "0".ljust(6)
    h += oct(mode)[2:].ljust(8)
    h += str(size).ljust(10)
    h += "`\n"
    return h.encode()


def build_ar(parts):
    out = io.BytesIO()
    out.write(b"!<arch>\n")
    for name, payload in parts:
        out.write(ar_header(name, len(payload)))
        out.write(payload)
        if len(payload) % 2:
            out.write(b"\n")
    return out.getvalue()


zss_bytes = build_ar([
    ("debian-binary", b"2.0\n"),
    ("control.tar.gz", control_tar),
    ("data.tar.gz", data_tar),
])
open(os.path.join(DEBDIR, DEBNAME), "wb").write(zss_bytes)
print("DEB built:", DEBNAME, len(zss_bytes), "bytes")

# ---------- 2) copy ElleKit + AppSync into debs/ ----------
ELLEKIT_NAME = "ellekit_1.2_iphoneos-arm64.deb"
APPSYNC_NAME = "ai.akemi.appsyncunified_116.0_iphoneos-arm64.deb"
shutil.copyfile(ELLEKIT_SRC, os.path.join(DEBDIR, ELLEKIT_NAME))
shutil.copyfile(APPSYNC_SRC, os.path.join(DEBDIR, APPSYNC_NAME))
elle_bytes = open(ELLEKIT_SRC, "rb").read()
app_bytes = open(APPSYNC_SRC, "rb").read()
print("copied", ELLEKIT_NAME, len(elle_bytes), "bytes")
print("copied", APPSYNC_NAME, len(app_bytes), "bytes")

# ---------- 3) Packages index (3 entries) ----------
def pkg_entry(control_text, filename, sums, keep_fields_only=True):
    """Rebuild a Packages stanza from a control file. Order核心字段在前
    (Package/Name/Version/Architecture...)，删除过时字段，追加校验和。"""
    drop = {"Filename", "Size", "MD5sum", "SHA256", "SHA1", "Icon",
            "Depiction", "Installed-Size"}
    # 解析为字段块（支持 Description 续行）
    fields = []  # list of (key, [lines...])
    for ln in control_text.strip().splitlines():
        if ln and not ln[0].isspace() and ":" in ln:
            key = ln.split(":", 1)[0].strip()
            fields.append((key, [ln]))
        elif fields:
            fields[-1][1].append(ln)
    fields = [(k, v) for k, v in fields if k not in drop]
    priority = ["Package", "Name", "Version", "Architecture", "Author",
                "Maintainer", "Section", "Priority", "Depends", "Provides",
                "Conflicts", "Replaces", "Description", "Homepage"]
    def rank(k):
        return priority.index(k) if k in priority else len(priority)
    fields.sort(key=lambda kv: rank(kv[0]))
    lines = []
    for k, v in fields:
        lines.extend(v)
    body = "\n".join(lines).rstrip() + "\n"
    body += f"Filename: {filename}\n"
    body += f"Size: {sums['size']}\n"
    body += f"MD5sum: {sums['md5']}\n"
    body += f"SHA256: {sums['sha256']}\n"
    return body + "\n"


zss_ctrl_pkgs = f"""Package: {PKG}
Version: {VER}
Architecture: {ARCH}
Maintainer: KOS <kos@example.com>
Author: KOS
Section: Applications
Priority: optional
Depends: mobilesubstrate (>= 0.9.5100)
Filename: debs/{DEBNAME}
Size: {len(zss_bytes)}
MD5sum: {hashlib.md5(zss_bytes).hexdigest()}
SHA256: {hashlib.sha256(zss_bytes).hexdigest()}
Name: {NAME}
Description: {DESC_SHORT}
 {DESC_LONG}
Homepage: https://mctop.top/sidestore/

"""

elle_ctrl = read_control_from_deb(ELLEKIT_SRC)
elle_entry = pkg_entry(elle_ctrl, f"debs/{ELLEKIT_NAME}", summarize(elle_bytes))

appsync_ctrl = read_control_from_deb(APPSYNC_SRC)
appsync_entry = pkg_entry(appsync_ctrl, f"debs/{APPSYNC_NAME}", summarize(app_bytes))

packages = zss_ctrl_pkgs + elle_entry + appsync_entry
open(os.path.join(REPO, "Packages"), "w", encoding="utf-8").write(packages)
with open(os.path.join(REPO, "Packages.gz"), "wb") as raw:
    with gzip.GzipFile(filename="", mode="wb", fileobj=raw, mtime=0) as gz:
        gz.write(packages.encode())
print("Packages / Packages.gz written (3 packages)")

# ---------- 4) Release ----------
def hsum(path, algo):
    return hashlib.new(algo, open(path, "rb").read()).hexdigest()

pkg_path = os.path.join(REPO, "Packages")
pkggz_path = os.path.join(REPO, "Packages.gz")
rel = f"""Origin: 掌上求生源
Label: 掌上求生源
Suite: stable
Codename: stable
Architectures: {ARCH}
Components: main
Description: iOS 掌上求生账号管理工具 - 真服 8.148.81.243 (含 AppSync 依赖)
Date: {formatdate(usegmt=True)}

MD5Sum:
 {hsum(pkg_path,'md5')} {os.path.getsize(pkg_path)} Packages
 {hsum(pkggz_path,'md5')} {os.path.getsize(pkggz_path)} Packages.gz
SHA1:
 {hsum(pkg_path,'sha1')} {os.path.getsize(pkg_path)} Packages
 {hsum(pkggz_path,'sha1')} {os.path.getsize(pkggz_path)} Packages.gz
SHA256:
 {hsum(pkg_path,'sha256')} {os.path.getsize(pkg_path)} Packages
 {hsum(pkggz_path,'sha256')} {os.path.getsize(pkggz_path)} Packages.gz
"""
open(os.path.join(REPO, "Release"), "w", encoding="utf-8").write(rel)
print("Release written")

# ---------- 5) CydiaIcon.png ----------
try:
    from PIL import Image
    src_icon = os.path.join(ROOT, "sidestore_repo", "assets", "icon.png")
    im = Image.open(src_icon).convert("RGBA").resize((60, 60), Image.LANCZOS)
    im.save(os.path.join(REPO, "CydiaIcon.png"))
    print("CydiaIcon.png written")
except Exception as e:
    print("icon skip:", e)

print("\n=== repo tree ===")
for dp, dn, fn in os.walk(REPO):
    for f in fn:
        p = os.path.join(dp, f)
        print(os.path.relpath(p, REPO), os.path.getsize(p), "bytes")
