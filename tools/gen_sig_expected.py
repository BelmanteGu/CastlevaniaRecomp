#!/usr/bin/env python3
"""Gera a impressao digital esperada da assinatura do APK (SHA-256 do certificado de private/signing/release.jks) como
dois vetores XOR (nao fica como uma sequencia de 32 bytes facil de achar), para o C++ e para o Java.
Uso: python3 tools/gen_sig_expected.py     (saidas: runtime/src/sig_expected.h e android/.../SigExpected.java)"""
import os
import re
import secrets
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
props = dict(l.strip().split("=", 1) for l in open(f"{ROOT}/private/signing/signing.properties") if "=" in l)
keytool = os.path.join(os.environ.get("JAVA_HOME", os.path.expanduser("~/.local/jdk21")), "bin", "keytool")
out = subprocess.check_output([keytool, "-list", "-v", "-keystore", props["storeFile"], "-storepass", props["storePassword"],
                               "-alias", props["keyAlias"]], text=True)
fp = re.search(r"SHA256:\s*([0-9A-F:]{95})", out).group(1)
want = bytes(int(x, 16) for x in fp.split(":"))
key = secrets.token_bytes(32)
mixed = bytes(a ^ b for a, b in zip(want, key))


def arr(b, signed):
    return ", ".join(str((x - 256) if signed and x > 127 else x) for x in b)


open(f"{ROOT}/runtime/src/sig_expected.h", "w").write(
    "// Gerado por tools/gen_sig_expected.py: impressao digital esperada do certificado (XOR de dois vetores).\n"
    "#pragma once\n#include <cstdint>\n"
    f"static const uint8_t kSigA[32] = {{{arr(key, False)}}};\n"
    f"static const uint8_t kSigB[32] = {{{arr(mixed, False)}}};\n")
jdir = f"{ROOT}/android/castlevania/java/io/github/belmantegu/castlevaniarecomp"
open(f"{jdir}/SigExpected.java", "w").write(
    "package io.github.belmantegu.castlevaniarecomp;\n\n"
    "/** Gerado por tools/gen_sig_expected.py: impressao digital esperada do certificado (XOR de dois vetores). */\n"
    "final class SigExpected {\n"
    f"    static final byte[] A = {{{arr(key, True)}}};\n"
    f"    static final byte[] B = {{{arr(mixed, True)}}};\n"
    "    private SigExpected() {}\n}\n")
print("ok", fp[:11] + "...")
