"""Write the TopManga extension repo (the `repo` branch) from the local release build.

    python -I tools/publish-repo.py <repo-dir>

Reads every src/<lang>/<name>/build/keiyoushi-source-info.json with its signed APK and JAR, copies them into
<repo-dir>/apk/ and the icon into <repo-dir>/icon/, and writes:
  index.pb        what Mihon 0.20.1+ reads (gzip protobuf, .github/scripts/index.proto)
  index.json      the same as JSON (readable)
  index.min.json  the older list format, for older Mihon versions and forks
  repo.json       the repo's name, website and signing key fingerprint

Built and published from this PC only: no GitHub Actions.
"""

import gzip
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".github" / "scripts"))

import index_pb2  # noqa: E402
from google.protobuf import json_format  # noqa: E402

RAW_BASE = "https://raw.githubusercontent.com/coberjack6/topmanga-extensions/repo"
WEBSITE = "https://topmanga.world"
REPO_NAME = "TopManga"
FINGERPRINT_FILE = Path("D:/Dev/topmanga-signing/fingerprint.txt")
ICON_FILE = "res/mipmap-xxxhdpi/ic_launcher.png"


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = Path(sys.argv[1]).resolve()
    fingerprint = FINGERPRINT_FILE.read_text(encoding="ascii").strip()
    if len(fingerprint) != 64:
        sys.exit(f"bad fingerprint in {FINGERPRINT_FILE}")

    for sub in ("apk", "icon"):
        shutil.rmtree(out / sub, ignore_errors=True)
        (out / sub).mkdir(parents=True)

    extensions = []
    legacy = []
    for info_file in sorted(ROOT.glob("src/*/*/build/keiyoushi-source-info.json")):
        info = json.loads(info_file.read_text(encoding="utf-8"))
        build = info_file.parent
        apk = next((build / "outputs/apk/release").glob("*.apk"))
        jar = next((build / "outputs/jar/release").glob("*.jar"))
        pkg = info["packageName"]
        shutil.copy2(apk, out / "apk" / apk.name)
        shutil.copy2(jar, out / "apk" / jar.name)
        icon = build.parent / ICON_FILE
        if icon.exists():
            shutil.copy2(icon, out / "icon" / f"{pkg}.png")

        extensions.append(
            index_pb2.Extension(
                name=info["name"],
                packageName=pkg,
                resources=index_pb2.Resources(
                    apkUrl=f"{RAW_BASE}/apk/{apk.name}",
                    jarUrl=f"{RAW_BASE}/apk/{jar.name}",
                    iconUrl=f"{RAW_BASE}/icon/{pkg}.png",
                ),
                extensionLib=info["extensionLib"],
                versionCode=info["versionCode"],
                versionName=info["versionName"],
                contentWarning=info["contentWarning"],
                sources=[
                    index_pb2.Source(
                        id=int(s["id"]),
                        name=s["name"],
                        language=s["lang"],
                        homeUrl=s["baseUrl"],
                        mirrorUrls=s.get("mirrorUrls", []),
                    )
                    for s in info["sources"]
                ],
            )
        )
        legacy.append(
            {
                "name": f"Tachiyomi: {info['name']}",
                "pkg": pkg,
                "apk": apk.name,
                "lang": info["module"].split(".")[0],
                "code": info["versionCode"],
                "version": info["versionName"],
                # 2 = MIXED, 3 = NSFW (index.proto): both carry adult content.
                "nsfw": 1 if info["contentWarning"] >= 2 else 0,
                "sources": [{"name": s["name"], "lang": s["lang"], "id": str(s["id"]), "baseUrl": s["baseUrl"]} for s in info["sources"]],
            }
        )
        print(f"{pkg} {info['versionName']} ({info['versionCode']})")

    if not extensions:
        sys.exit("no release build found: run gradlew :src:en:topmanga:assembleRelease first")

    index = index_pb2.Index(
        name=REPO_NAME,
        badgeLabel="TOP",
        signingKey=fingerprint,
        contact=index_pb2.Contact(website=WEBSITE),
        extensionList=index_pb2.ExtensionList(extensions=extensions),
        iconUrl=f"{RAW_BASE}/icon/{extensions[0].packageName}.png",
    )
    (out / "index.json").write_text(
        json_format.MessageToJson(index, always_print_fields_with_no_presence=False, preserving_proto_field_name=True),
        encoding="utf-8",
    )
    (out / "index.pb").write_bytes(gzip.compress(index.SerializeToString(deterministic=True), mtime=0))
    (out / "index.min.json").write_text(json.dumps(legacy, separators=(",", ":")), encoding="utf-8")
    repo = {
        "index_v2": f"{RAW_BASE}/index.pb",
        "meta": {"name": REPO_NAME, "shortName": "TopManga", "website": WEBSITE, "signingKeyFingerprint": fingerprint},
    }
    (out / "repo.json").write_text(json.dumps(repo, indent=2) + "\n", encoding="utf-8")
    print(f"written to {out}")


if __name__ == "__main__":
    main()
