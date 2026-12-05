#!/usr/bin/env python3
import re
import struct
import sys
from pathlib import Path
from zipfile import ZipFile


ENTRY = "dev.cybr47.iossb.hook.StatusBarModule"
METADATA = "META-INF/xposed/"


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def defined_classes(dex):
    def word(offset):
        return struct.unpack_from("<I", dex, offset)[0]

    string_ids, type_ids = word(60), word(68)
    for offset in range(word(100), word(100) + 32 * word(96), 32):
        string_index = word(type_ids + 4 * word(offset))
        cursor = word(string_ids + 4 * string_index)
        while dex[cursor] & 0x80:
            cursor += 1
        cursor += 1
        yield dex[cursor:dex.index(0, cursor)].decode("utf-8", errors="replace")


def check(path):
    with ZipFile(path) as apk:
        require(apk.testzip() is None, "Corrupt entry")
        require(apk.read(METADATA + "java_init.list").decode().split() == [ENTRY], "Invalid Java entry")
        require(apk.read(METADATA + "scope.list").decode().split() == ["com.android.systemui"],
                "Unexpected hooking scope")
        props = dict(line.split("=", 1) for line in apk.read(METADATA + "module.prop").decode().splitlines())
        require(props.get("minApiVersion") == props.get("targetApiVersion") == "102", "Wrong Xposed API")
        require(props.get("staticScope") == "true", "Scope must be static")
        require("assets/xposed_init" not in apk.namelist(), "Legacy module initializer")

        classes = {name for dex in apk.namelist() if re.fullmatch(r"classes\d*\.dex", dex)
                   for name in defined_classes(apk.read(dex))}
        require("L" + ENTRY.replace(".", "/") + ";" in classes, "Xposed entry missing from DEX")
        require("Lio/github/libxposed/service/XposedProvider;" in classes, "Remote service provider missing")
        require(not any(name.startswith(("Lio/github/libxposed/api/", "Lde/robv/android/xposed/"))
                        for name in classes), "APK contains framework API classes")
        print(f"Verified {path.name}: modern metadata, scoped entry, Remote Preferences provider, no framework API")


if __name__ == "__main__":
    for name in sys.argv[1:]:
        try:
            check(Path(name))
        except (KeyError, ValueError) as error:
            raise SystemExit(f"{name}: {error}") from error
