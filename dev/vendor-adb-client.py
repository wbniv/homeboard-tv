#!/usr/bin/env python3
"""Vendor the ADB client Homeboard's TV cleanup pairs and connects with (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 2).

Copies, at pinned commits, the library sources only:
  vendor/libadb-android/  libadb-android 3.1.1 (GPL-3.0-or-later OR Apache-2.0; Homeboard takes Apache-2.0)
  vendor/spake2-java/     spake2-java 2.2.1 plus its two arithmetic fixes (39dc3b8), its pure-Java module (LGPL-3.0)
applies vendor/patches/, and writes each directory's provenance.json with the SHA-256 of every copied file. The build.gradle files beside them are
Homeboard's own and are not overwritten. Run it again after changing a pin; `--check` only compares the hashes.

Usage: python3 dev/vendor-adb-client.py [--check]
"""
import hashlib, json, pathlib, re, shutil, subprocess, sys, tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
PINS = {
    "libadb-android": {
        "repository": "https://github.com/MuntashirAkon/libadb-android",
        "tag": "3.1.1",
        "commit": "c849886ebc6d48e7b46d967e78a6bb65c90c3b74",
        "licence": "Apache-2.0 (chosen from GPL-3.0-or-later OR Apache-2.0)",
        "copy": {"COPYING": "COPYING", "LICENSES/Apache-2.0": "LICENSES/Apache-2.0", "README.md": "README.md",
                 "libadb/src/main/java": "src/main/java"},
        # A one-line debug print ("Using custom TLSv1.3 provider...") that would reach logcat as System.out.
        "drop_lines": [r"^\s*System\.out\.print"],
        # The pairing reaches SPAKE2 only through Homeboard's narrow interface (launcher/spake2), so replacing
        # spake2-java before the first public release touches one class there, not vendored code.
        "replace": {"src/main/java/io/github/muntashirakon/adb/PairingAuthCtx.java": [
            ("import io.github.muntashirakon.crypto.spake2.Spake2Context;\n", "import com.gathin.tvhome.spake2.Spake2;\n"),
            ("import io.github.muntashirakon.crypto.spake2.Spake2Role;\n", ""),
            ("private final Spake2Context mSpake2Ctx;", "private final Spake2 mSpake2Ctx;"),
            ("Spake2Context spake25519 = new Spake2Context(Spake2Role.Alice, CLIENT_NAME, SERVER_NAME);",
             "Spake2 spake25519 = Spake2.adbClient();"),
            ("Spake2Context spake25519 = new Spake2Context(Spake2Role.Bob, SERVER_NAME, CLIENT_NAME);",
             "Spake2 spake25519 = Spake2.adbServer();"),
            ("private PairingAuthCtx(Spake2Context spake25519,", "private PairingAuthCtx(Spake2 spake25519,"),
            ("mSpake2Ctx.generateMessage(password)", "mSpake2Ctx.start(password)"),
            ("mSpake2Ctx.processMessage(theirMsg)", "mSpake2Ctx.finish(theirMsg)"),
        ]},
        # How a stream opens and ends: upstream told a finished command from a failed one by timing, dropped unread output,
        # and took a lost connection for the end of the output (Cast1, 2026-12-19; AdbStreamEndTest).
        "patches": ["libadb-android-stream-end.patch"],
        "upstream_dependencies": ["androidx.annotation:annotation:1.9.1", "org.bouncycastle:bcprov-jdk15to18:1.81",
                                  "com.github.MuntashirAkon.spake2-java:spake2-android:2.2.1 (replaced by the pure-Java module below)"],
    },
    "spake2-java": {
        "repository": "https://github.com/MuntashirAkon/spake2-java",
        # Two commits after the 2.2.1 tag: c24e0aa and 39dc3b8 fix Ed25519 point decoding (a sign-extended s[31]) and
        # int overflows in field multiply and square. At 2.2.1 two Java contexts disagree or throw "not on the curve",
        # and pairing with Cast1's adbd failed with the right code (2026-12-19).
        "tag": "2.2.1+39dc3b8",
        "commit": "39dc3b803874bebbaf0237bc9d6bba2ea0b3f31b",
        "licence": "LGPL-3.0",
        "copy": {"LICENSE": "LICENSE", "README.md": "README.md", "java/src/main/java": "src/main/java"},
        "upstream_dependencies": [],
        # Debug prints of SPAKE2 internals, the private scalar included, would reach logcat as System.out.
        "drop_lines": [r"^\s*System\.out\.print"],
    },
}

NOTICE = "Changed for Homeboard, 2026-12: see local_changes in this library's provenance.json."


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def hashes(base, copy):
    out = {}
    for dest in copy.values():
        p = base / dest
        for f in sorted([p] if p.is_file() else [x for x in p.rglob("*") if x.is_file()]):
            out[str(f.relative_to(base))] = sha(f)
    return out


def main():
    if any(a in ("-h", "--help") for a in sys.argv[1:]):
        print(__doc__); return 0
    check = "--check" in sys.argv[1:]
    bad = 0
    for name, pin in PINS.items():
        dest = ROOT / "vendor" / name
        if check:
            recorded = json.loads((dest / "provenance.json").read_text())["files"]
            now = hashes(dest, pin["copy"])
            if now != recorded:
                bad += 1
                print(f"{name}: files differ from provenance.json:",
                      sorted(set(now.items()) ^ set(recorded.items()))[:6])
            else:
                print(f"{name}: {len(now)} files match provenance.json")
            continue
        with tempfile.TemporaryDirectory() as tmp:
            src = pathlib.Path(tmp) / name
            subprocess.run(["git", "clone", "--quiet", pin["repository"], str(src)], check=True)
            subprocess.run(["git", "-C", str(src), "checkout", "--quiet", pin["commit"]], check=True)
            for s, d in pin["copy"].items():
                target = dest / d
                if target.exists():
                    shutil.rmtree(target) if target.is_dir() else target.unlink()
                target.parent.mkdir(parents=True, exist_ok=True)
                (shutil.copytree if (src / s).is_dir() else shutil.copy2)(src / s, target)
        upstream, changes = hashes(dest, pin["copy"]), []
        for pattern in pin.get("drop_lines", []):
            rx = re.compile(pattern)
            for f in sorted(x for x in dest.rglob("*.java")):
                lines = f.read_text().splitlines(keepends=True)
                kept = [l for l in lines if not rx.search(l)]
                if len(kept) != len(lines):
                    f.write_text("".join(kept))
                    changes.append(f"{f.relative_to(dest)}: dropped {len(lines) - len(kept)} line(s) matching {pattern}")
        for rel, edits in pin.get("replace", {}).items():
            f = dest / rel
            text = f.read_text()
            for old, new in edits:
                if text.count(old) != 1:
                    raise SystemExit(f"{name}: {rel}: expected one {old!r}, found {text.count(old)}")
                text = text.replace(old, new)
            f.write_text(text)
            changes.append(f"{rel}: {len(edits)} replacement(s) so SPAKE2 is reached only through com.gathin.tvhome.spake2.Spake2")
        for patch in pin.get("patches", []):
            subprocess.run(["git", "apply", f"--directory=vendor/{name}", f"vendor/patches/{patch}"], cwd=ROOT, check=True)
            changes.append(f"vendor/patches/{patch} applied")
        # Both licences ask for a notice in every changed file.
        for rel, digest in hashes(dest, pin["copy"]).items():
            if digest != upstream[rel]:
                f = dest / rel
                f.write_text(f"// {NOTICE}\n" + f.read_text())
        provenance = {k: pin[k] for k in ("repository", "tag", "commit", "licence", "upstream_dependencies")}
        provenance["files"] = hashes(dest, pin["copy"])
        provenance["local_changes"] = changes
        (dest / "provenance.json").write_text(json.dumps(provenance, indent=2) + "\n")
        print(f"{name}: {len(provenance['files'])} files at {pin['commit'][:12]}")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
