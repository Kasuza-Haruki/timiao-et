#!/usr/bin/env python3
"""Check a built EasyTier JNI library or final Release APK.

Verifies:
  1. The JNI export is present (`Java_com_easytier_jni_EasyTierJNI_runNetworkInstance`).
  2. Core FFI symbols are statically linked (not left undefined in SHT_DYNSYM).
  3. DT_NEEDED contains only standard Android system libraries (no libeasytier_ffi.so).
  4. Every PT_LOAD segment is aligned to 16 KB (0x4000) for Android 15+ devices.
  5. With --apk: both arm64-v8a and x86_64 .so files exist inside the APK, meet
     minimum size thresholds, and pass checks 1-4.

Uses only the Python standard library.

  check-elf.py [--summary] LIB.so [...]
  check-elf.py --apk APP.apk [--min-apk-mb 20] [--min-so-mb 10]
"""
import os
import struct
import sys
import tempfile
import zipfile

EXPORT = "Java_com_easytier_jni_EasyTierJNI_runNetworkInstance"
FORBIDDEN_UNDEF = (
    "run_network_instance",
    "parse_config",
    "set_tun_fd",
    "collect_network_infos",
    "retain_network_instance",
)
ALLOWED_NEEDED = {
    "libc.so",
    "libm.so",
    "libdl.so",
    "liblog.so",
    "libandroid.so",
    "libz.so",
    "libstdc++.so",
}
REQUIRED_ABIS = ("arm64-v8a", "x86_64")
SO_BASENAME = "libeasytier_android_jni.so"
REQUIRED_ALIGN = 0x4000
PT_LOAD = 1
SHT_DYNAMIC = 6
SHT_DYNSYM = 11
DT_NULL = 0
DT_NEEDED = 1
SHN_UNDEF = 0
ELF64_EHDR = struct.Struct("<16sHHIQQQIHHHHHH")
ELF64_PHDR = struct.Struct("<IIQQQQQQ")
ELF64_SHDR = struct.Struct("<IIQQQQIIQQ")
ELF64_SYM = struct.Struct("<IBBHQQ")
ELF64_DYN = struct.Struct("<qQ")


class Problem(Exception):
    pass


def unpack(fmt, data, offset):
    try:
        return fmt.unpack_from(data, offset)
    except struct.error as exc:
        raise Problem(f"truncated or malformed ELF: {exc}") from exc


def read_elf(path):
    try:
        with open(path, "rb") as fh:
            data = fh.read()
    except OSError as exc:
        raise Problem(f"cannot read file: {exc.strerror}") from exc
    if data[:4] != b"\x7fELF":
        raise Problem("not an ELF file")
    if len(data) < 16:
        raise Problem("truncated ELF header")
    if data[4:5] != b"\x02":
        raise Problem("only 64-bit ELF libraries are supported")
    if data[5:6] != b"\x01":
        raise Problem("only little-endian ELF libraries are supported")
    fields = unpack(ELF64_EHDR, data, 0)
    phoff, shoff = fields[5], fields[6]
    phentsize, phnum = fields[9], fields[10]
    shentsize, shnum = fields[11], fields[12]
    return data, phoff, phentsize, phnum, shoff, shentsize, shnum


def load_alignments(data, phoff, phentsize, phnum):
    if phoff == 0 or phnum == 0:
        raise Problem("no program headers")
    aligns = []
    for i in range(phnum):
        seg = unpack(ELF64_PHDR, data, phoff + i * phentsize)
        if seg[0] == PT_LOAD:
            aligns.append(seg[7])
    if not aligns:
        raise Problem("no PT_LOAD segments")
    return aligns


def parse_sections(data, shoff, shentsize, shnum):
    if shoff == 0 or shnum == 0:
        return None
    return [unpack(ELF64_SHDR, data, shoff + i * shentsize) for i in range(shnum)]


def dynamic_symbols(data, sections):
    """Return (defined, undefined) dynamic symbol name sets, or None if stripped."""
    if sections is None:
        return None
    for sh in sections:
        if sh[1] != SHT_DYNSYM:
            continue
        dynsym_off, dynsym_size, link, entsize = sh[4], sh[5], sh[6], sh[9]
        if link >= len(sections):
            raise Problem("dynamic symbol table has no string table")
        strtab_off, strtab_size = sections[link][4], sections[link][5]
        strings = data[strtab_off:strtab_off + strtab_size]
        entsize = entsize or ELF64_SYM.size
        defined = set()
        undefined = set()
        for off in range(dynsym_off, dynsym_off + dynsym_size, entsize):
            st_name, _, _, st_shndx, _, _ = unpack(ELF64_SYM, data, off)
            if st_name == 0:
                continue
            end = strings.find(b"\x00", st_name)
            name = strings[st_name:end].decode("ascii", "replace")
            if st_shndx == SHN_UNDEF:
                undefined.add(name)
            else:
                defined.add(name)
        return defined, undefined
    raise Problem("no dynamic symbol table")


def needed_libraries(data, sections):
    """Return DT_NEEDED library names, or None if section headers are stripped."""
    if sections is None:
        return None
    for sh in sections:
        if sh[1] != SHT_DYNAMIC:
            continue
        dyn_off, dyn_size, link, entsize = sh[4], sh[5], sh[6], sh[9]
        if link >= len(sections):
            raise Problem("dynamic section has no string table")
        strtab_off, strtab_size = sections[link][4], sections[link][5]
        strings = data[strtab_off:strtab_off + strtab_size]
        entsize = entsize or ELF64_DYN.size
        libs = []
        for off in range(dyn_off, dyn_off + dyn_size, entsize):
            d_tag, d_val = unpack(ELF64_DYN, data, off)
            if d_tag == DT_NULL:
                break
            if d_tag == DT_NEEDED:
                end = strings.find(b"\x00", d_val)
                libs.append(strings[d_val:end].decode("ascii", "replace"))
        return libs
    return []


def check(path, summary, min_so_bytes=0):
    data, phoff, phentsize, phnum, shoff, shentsize, shnum = read_elf(path)
    if min_so_bytes and len(data) < min_so_bytes:
        raise Problem(f"library too small ({len(data)} bytes < {min_so_bytes} bytes)")
    aligns = load_alignments(data, phoff, phentsize, phnum)
    bad = [hex(a) for a in aligns if a < REQUIRED_ALIGN or a % REQUIRED_ALIGN]
    sections = parse_sections(data, shoff, shentsize, shnum)
    sym_sets = dynamic_symbols(data, sections)
    if sym_sets is None:
        has_export = EXPORT.encode() in data
        unresolved = []
        note = "export found in raw strings (section headers stripped)"
    else:
        defined, undefined = sym_sets
        has_export = EXPORT in defined
        unresolved = [s for s in FORBIDDEN_UNDEF if s in undefined]
        note = "export present"
    if not has_export:
        raise Problem(f"missing JNI export {EXPORT}")
    if unresolved:
        raise Problem(f"unresolved FFI symbol(s) (easytier-ffi not linked statically): {', '.join(unresolved)}")
    needed = needed_libraries(data, sections)
    if needed is not None:
        unexpected = [lib for lib in needed if lib not in ALLOWED_NEEDED]
        if unexpected:
            raise Problem(f"unexpected DT_NEEDED libraries: {', '.join(unexpected)}")
    if bad:
        raise Problem(f"PT_LOAD alignment must be {hex(REQUIRED_ALIGN)}, got {', '.join(bad)}")
    if summary:
        needed_str = ",".join(needed) if needed else "none"
        print(f"{path}: {len(data)} bytes, LOAD align {hex(REQUIRED_ALIGN)} x{len(aligns)}, {note}, NEEDED=[{needed_str}]")
    return True


def check_apk(apk_path, min_apk_mb, min_so_mb):
    if not os.path.isfile(apk_path):
        raise Problem(f"APK not found: {apk_path}")
    apk_size = os.path.getsize(apk_path)
    min_apk_bytes = int(min_apk_mb * 1024 * 1024)
    min_so_bytes = int(min_so_mb * 1024 * 1024)
    if apk_size < min_apk_bytes:
        raise Problem(f"APK too small ({apk_size} bytes < {min_apk_bytes} bytes); missing native kernel?")
    with zipfile.ZipFile(apk_path, "r") as zf, tempfile.TemporaryDirectory() as tmp:
        names = set(zf.namelist())
        for abi in REQUIRED_ABIS:
            entry = f"lib/{abi}/{SO_BASENAME}"
            if entry not in names:
                raise Problem(f"APK missing required native library: {entry}")
            extracted = os.path.join(tmp, f"{abi}-{SO_BASENAME}")
            with zf.open(entry) as src, open(extracted, "wb") as dst:
                dst.write(src.read())
            check(extracted, summary=True, min_so_bytes=min_so_bytes)
    print(f"{apk_path}: OK ({apk_size} bytes, all required ABIs verified)")
    return True


def main(argv):
    args = argv[1:]
    if not args:
        sys.stderr.write(__doc__)
        return 2
    if "--apk" in args:
        idx = args.index("--apk")
        if idx + 1 >= len(args):
            sys.stderr.write("Missing path after --apk\n")
            return 2
        apk_path = args[idx + 1]
        min_apk_mb = 20.0
        min_so_mb = 10.0
        if "--min-apk-mb" in args:
            min_apk_mb = float(args[args.index("--min-apk-mb") + 1])
        if "--min-so-mb" in args:
            min_so_mb = float(args[args.index("--min-so-mb") + 1])
        try:
            check_apk(apk_path, min_apk_mb, min_so_mb)
            return 0
        except (Problem, zipfile.BadZipFile) as exc:
            print(f"::error::{exc}" if not sys.stdout.isatty() else f"error: {exc}")
            return 1

    summary = "--summary" in args
    paths = [a for a in args if not a.startswith("--")]
    if not paths:
        sys.stderr.write(__doc__)
        return 2
    failed = False
    for path in paths:
        try:
            check(path, summary)
        except Problem as exc:
            message = f"{path}: {exc}" if summary else str(exc)
            print(f"::error::{message}" if not sys.stdout.isatty() else f"error: {message}")
            failed = True
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
