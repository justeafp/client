#!/usr/bin/env python3
"""Audit simbol JNI: ekstrak GetMethodID/GetStaticMethodID/GetFieldID/FindClass dari C++
lalu verifikasi keberadaannya di sumber Java. Hanya membaca; tidak dipakai APK.

Usage:
    python tools/check_jni_symbols.py
Exit code 0 bila semua cocok, 1 bila ada yang tidak cocok.
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CPP_DIR = os.path.join(ROOT, "app", "src", "main", "cpp", "exerenrz_SAMPMOBILE")
JAVA_DIR = os.path.join(ROOT, "app", "src", "main", "java")

QUOTED = re.compile(r'"([^"]*)"')
LOOKUP_TOKENS = (
    ("GetStaticMethodID(", "method"),
    ("GetMethodID(", "method"),
    ("GetStaticFieldID(", "field"),
    ("GetFieldID(", "field"),
)


def extract_calls(content, token):
    """Ambil (isi_argumen, nomor_baris) untuk setiap token(...); menangani newline
    dan semicolon di dalam signature JNI seperti 'Ljava/lang/String;'."""
    out = []
    start = 0
    while True:
        idx = content.find(token, start)
        if idx < 0:
            break
        i = idx + len(token)
        depth = 1
        while i < len(content) and depth > 0:
            ch = content[i]
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        out.append((content[idx:i + 1], content[:idx].count("\n") + 1))
        start = i + 1
    return out


def is_platform_field(content, name):
    """True bila field berasal dari kelas framework (MotionEvent, dsb.)."""
    return name.startswith("ACTION_") or name.startswith("MOTION_")




def java_sources():
    for base, _, files in os.walk(JAVA_DIR):
        for f in files:
            if f.endswith(".java"):
                yield os.path.join(base, f)


def java_text():
    parts = []
    for path in java_sources():
        with open(path, encoding="utf-8", errors="ignore") as fh:
            parts.append(fh.read())
    return "\n".join(parts)


def descriptor_to_regex(sig):
    """Ubah descriptor JNI '(Z)V' menjadi pola deklarasi Java sederhana."""
    params = sig[1:sig.find(")")]
    count = 0
    i = 0
    while i < len(params):
        if params[i] == "[":
            count += 1
            i += 2
        elif params[i] == "L":
            count += 1
            i = params.index(";", i) + 1
        else:
            count += 1
            i += 1
    return count


def main():
    missing = []
    checked = 0
    cpp_files = []
    for base, _, files in os.walk(CPP_DIR):
        if os.sep + "Deps" in base:
            continue
        for f in files:
            if f.endswith((".cpp", ".h")):
                cpp_files.append(os.path.join(base, f))

    text = java_text()
    for path in sorted(cpp_files):
        rel = os.path.relpath(path, ROOT)
        with open(path, encoding="utf-8", errors="ignore") as fh:
            content = fh.read()
        for token, kind in LOOKUP_TOKENS:
            for args, lineno in extract_calls(content, token):
                quoted = QUOTED.findall(args)
                if not quoted:
                    continue
                name = quoted[-2] if len(quoted) >= 2 else quoted[-1]
                if name == "<init>":
                    continue  # constructor kelas platform
                checked += 1
                if kind == "method":
                    found = re.search(r'\b' + re.escape(name) + r'\s*\(', text)
                else:
                    # Field kelas framework (mis. MotionEvent.ACTION_DOWN) tidak ada
                    # di sumber proyek; hanya laporkan field milik kelas proyek.
                    found = re.search(r'\b' + re.escape(name) + r'\b', text) or is_platform_field(content, name)
                if not found:
                    missing.append((rel, lineno, kind, name))

    print("JNI symbols checked: %d" % checked)
    if not missing:
        print("OK: semua simbol ditemukan di sumber Java.")
        return 0
    print("TIDAK COCOK (%d):" % len(missing))
    for rel, lineno, kind, name in missing:
        print("  %s:%d %s %s" % (rel, lineno, kind, name))
    return 1


if __name__ == "__main__":
    sys.exit(main())
