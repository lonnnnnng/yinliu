"""long: 从同一份签名 APK 生成更新元数据，发布和客户端校验保持一致。"""
import hashlib
import json
import pathlib
import re
import shutil
import subprocess
import sys
import os

version = sys.argv[1]
assert re.fullmatch(r"\d+\.\d+\.\d+", version)
source = pathlib.Path("app/build.gradle.kts").read_text()
assert f'versionName = "{version}"' in source
code = int(re.search(r'versionCode = (\d+)', source).group(1))
apk = pathlib.Path("app/build/outputs/apk/release/app-release.apk")
sdk = pathlib.Path(os.environ.get("ANDROID_HOME", os.environ.get("ANDROID_SDK_ROOT", str(pathlib.Path.home() / "Library/Android/sdk"))))
build_tools = sorted((sdk / "build-tools").iterdir(), key=lambda x: [int(n) for n in re.findall(r'\d+', x.name)])[-1]
subprocess.run([str(build_tools / "apksigner"), "verify", str(apk)], check=True)
badging = subprocess.check_output([str(build_tools / "aapt"), "dump", "badging", str(apk)], text=True)
assert "name='com.lonnnnnng.musicplayer'" in badging.splitlines()[0]
assert f"versionName='{version}'" in badging.splitlines()[0] and f"versionCode='{code}'" in badging.splitlines()[0]
output = pathlib.Path("build/release")
output.mkdir(parents=True, exist_ok=True)
name = f"yinliu-v{version}-release.apk"
shutil.copy2(apk, output / name)
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
(output / "SHA256SUMS").write_text(f"{digest}  {name}\n")
(output / "update.json").write_text(json.dumps({
    "version": version, "versionCode": code, "notes": pathlib.Path("release-notes.md").read_text(),
    "apkUrl": f"https://github.com/lonnnnnng/yinliu/releases/download/v{version}/{name}",
    "size": apk.stat().st_size, "sha256": digest,
}, ensure_ascii=False, indent=2))
print(f"Prepared {name}, update.json, SHA256SUMS")
