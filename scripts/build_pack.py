#!/usr/bin/env python3
"""把 packs_src/<gameId>/ 打成资源包 zip，并更新 site/packs.json。

用法:
    python scripts/build_pack.py                 # 构建 packs_src/ 下全部资源包
    python scripts/build_pack.py --game hsr      # 只构建指定游戏

目录约定:
    packs_src/<gameId>/         资源包解压后的根目录（hsr/*.json、modules/、wiki_icons/、*.db）
    构建产物 → build/packs/GameWIKIS-<gameId>-<version>.zip
    packages 清单 → site/packs.json（url 指向 Gitee 镜像，mirrors 列 GitHub）

只打包，不上传。发布用 scripts/deploy_release.py（同时上传软件本体 APK 与资源包）。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sqlite3
import sys
import zipfile
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "packs_src"
OUT_DIR = ROOT / "build" / "packs"
SITE = ROOT / "site"
CATALOG = SITE / "packs.json"
GITHUB_REPO = "biirekha857-star/gamewikis"
GITEE_REPO = "miguan443/gamewikis"


def read_meta(db_path: Path) -> dict[str, str]:
    uri = db_path.resolve().as_uri() + "?mode=ro"
    conn = sqlite3.connect(uri, uri=True)
    try:
        rows = conn.execute("select key, value from meta").fetchall()
    finally:
        conn.close()
    return {str(k): str(v) for k, v in rows}


def find_db(dir_path: Path) -> Path | None:
    for p in sorted(dir_path.glob("*.db")):
        if p.is_file():
            return p
    return None


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def build_game(game_id: str) -> tuple[Path, dict]:
    src_dir = SRC / game_id
    if not src_dir.is_dir():
        raise SystemExit(f"❌ 找不到资源包源目录：{src_dir}")
    db = find_db(src_dir)
    if db is None:
        raise SystemExit(f"❌ {src_dir} 下缺少 *.db 数据包文件")
    meta = read_meta(db)
    version = meta.get("pack_version") or datetime.now().strftime("%Y.%m.%d")
    game_name = meta.get("game_name") or game_id
    packages = [p.strip() for p in (meta.get("package_names") or "").split(",") if p.strip()]

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    zip_path = OUT_DIR / f"GameWIKIS-{game_id}-{version}.zip"

    files = sorted(
        (p for p in src_dir.rglob("*") if p.is_file()),
        key=lambda p: p.relative_to(src_dir).as_posix(),
    )
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for p in files:
            arc = p.relative_to(src_dir).as_posix()
            zf.write(p, arc)

    tag = f"pack-{game_id}-{version}"
    gitee_url = f"https://gitee.com/{GITEE_REPO}/releases/download/{tag}/{zip_path.name}"
    github_url = f"https://github.com/{GITHUB_REPO}/releases/download/{tag}/{zip_path.name}"
    entry = {
        "gameId": game_id,
        "gameName": game_name,
        "packVersion": version,
        # Gitee 为主源（国内访问快），GitHub 作为镜像；客户端会在主源失败时重试 mirrors
        "url": gitee_url,
        "mirrors": [github_url],
        "size": zip_path.stat().st_size,
        "sha256": sha256_of(zip_path),
        "packages": packages,
        "updatedAt": datetime.now().strftime("%Y-%m-%d"),
    }
    print(f"📦 {zip_path.relative_to(ROOT)}  {entry['size'] / 1048576:.2f} MB  {len(files)} 个文件")
    print(f"   {game_id} v{version}  sha256={entry['sha256'][:16]}…  packages={len(packages)} 个")
    return zip_path, entry


def update_catalog(entries: list[dict]) -> None:
    existing: dict[str, dict] = {}
    if CATALOG.exists():
        try:
            data = json.loads(CATALOG.read_text(encoding="utf-8"))
            for p in data.get("packs", []):
                if isinstance(p, dict) and p.get("gameId"):
                    existing[p["gameId"]] = p
        except Exception as exc:
            print(f"⚠️ 读取旧 {CATALOG.name} 失败，将重建：{exc}", file=sys.stderr)
    for entry in entries:
        old = existing.get(entry["gameId"])
        if old and old.get("sha256") == entry["sha256"] and old.get("updatedAt"):
            # 内容和上次一致时保留日期，避免无意义改动
            entry["updatedAt"] = old["updatedAt"]
        existing[entry["gameId"]] = entry
    ordered = sorted(existing.values(), key=lambda p: (p.get("gameId") != "hsr", str(p.get("gameId"))))
    payload = {"version": 1, "packs": ordered}
    SITE.mkdir(parents=True, exist_ok=True)
    CATALOG.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"📝 已更新 {CATALOG.relative_to(ROOT)}（{len(ordered)} 个资源包）")


def main(argv: list[str] | None = None) -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="构建 GameWIKIS 资源包 zip 并更新 site/packs.json")
    ap.add_argument("--game", default="", help="只构建指定 gameId（默认构建 packs_src 下的全部）")
    args = ap.parse_args(argv)

    if args.game:
        game_ids = [args.game]
    else:
        game_ids = sorted(p.name for p in SRC.iterdir() if p.is_dir()) if SRC.is_dir() else []
    if not game_ids:
        print("❌ packs_src/ 下没有可构建的资源包目录", file=sys.stderr)
        return 1
    entries = []
    for gid in game_ids:
        _, entry = build_game(gid)
        entries.append(entry)
    update_catalog(entries)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
