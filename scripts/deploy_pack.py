#!/usr/bin/env python3
"""构建并发布 GameWIKIS 资源包到 GitHub Releases，然后更新并部署 Worker 上的 packs.json。

用法:
    python scripts/deploy_pack.py --game hsr
    python scripts/deploy_pack.py                 # 发布全部 packs_src 下的资源包

凭据:
    GITHUB_TOKEN / GH_TOKEN 环境变量，或 local.properties 的 gamewikis.githubToken，
    或 E:/work/m7a/API凭证.md 里的 GitHub PAT（biirekha857-star 账号）。
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REPO = "biirekha857-star/gamewikis"
API = "https://api.github.com"
UPLOADS = "https://uploads.github.com"
TOKEN_FILE = Path(r"E:/work/m7a/API凭证.md")
DEFAULT_PROPS = ROOT / "local.properties"


def read_props(path: Path) -> dict[str, str]:
    if not path.exists():
        return {}
    out: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        s = line.strip()
        if not s or s.startswith("#") or "=" not in s:
            continue
        k, v = s.split("=", 1)
        out[k.strip()] = v.strip()
    return out


def read_token(props: dict[str, str]) -> str:
    for env in ("GITHUB_TOKEN", "GH_TOKEN"):
        value = os.environ.get(env, "").strip()
        if value:
            return value
    value = props.get("gamewikis.githubToken", "").strip()
    if value:
        return value
    if TOKEN_FILE.exists():
        text = TOKEN_FILE.read_text(encoding="utf-8", errors="replace")
        m = re.search(r"(?:ghp_|github_pat_)[A-Za-z0-9_]+", text)
        if m:
            return m.group(0)
    return ""


def gh(token: str, method: str, url: str, body: dict | bytes | None = None, ctype: str = "application/json", timeout: int = 120):
    data = None
    if isinstance(body, dict):
        data = json.dumps(body).encode("utf-8")
    elif isinstance(body, bytes):
        data = body
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {token}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "GameWIKIS-pack-deploy")
    if data is not None:
        req.add_header("Content-Type", ctype)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read()
            return resp.status, (json.loads(raw.decode("utf-8") or "{}") if raw else {})
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except json.JSONDecodeError:
            return exc.code, {"message": raw[:300]}


def head_ok(url: str) -> int:
    try:
        req = urllib.request.Request(
            url,
            method="HEAD",
            headers={"User-Agent": "Mozilla/5.0 (compatible; GameWIKIS-deploy-check)"},
        )
        with urllib.request.urlopen(req, timeout=60) as resp:
            return resp.status
    except urllib.error.HTTPError as exc:
        return exc.code
    except Exception:
        return 0


def main(argv: list[str] | None = None) -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="发布 GameWIKIS 资源包到 GitHub Releases 并部署 Worker")
    ap.add_argument("--game", default="", help="只发布指定 gameId（默认全部）")
    ap.add_argument("--props", type=Path, default=DEFAULT_PROPS)
    ap.add_argument("--no-worker", action="store_true", help="只发布 GitHub Release，不部署 Worker")
    ap.add_argument("--force-upload", action="store_true", help="即使远端 asset 大小相同也强制重传")
    args = ap.parse_args(argv)

    props = read_props(args.props)
    token = read_token(props)
    if not token:
        print("❌ 缺少 GitHub Token（GITHUB_TOKEN 或 E:/work/m7a/API凭证.md）", file=sys.stderr)
        return 1

    import build_pack  # 同目录脚本

    if args.game:
        game_ids = [args.game]
    else:
        game_ids = sorted(p.name for p in build_pack.SRC.iterdir() if p.is_dir()) if build_pack.SRC.is_dir() else []
    if not game_ids:
        print("❌ packs_src/ 下没有资源包", file=sys.stderr)
        return 1

    entries = []
    zips: dict[str, Path] = {}
    for gid in game_ids:
        zip_path, entry = build_pack.build_game(gid)
        zips[gid] = zip_path
        entries.append(entry)

    for entry in entries:
        gid = entry["gameId"]
        zip_path = zips[gid]
        version = entry["packVersion"]
        tag = f"pack-{gid}-{version}"
        asset_name = zip_path.name
        release_name = f"资源包 · {entry['gameName']} v{version}"

        code, release = gh(token, "GET", f"{API}/repos/{REPO}/releases/tags/{tag}")
        if code == 404:
            body = {
                "tag_name": tag,
                "name": release_name,
                "body": (
                    f"GameWIKIS 资源包（{entry['gameName']}）\n\n"
                    f"- gameId: `{gid}`\n"
                    f"- 资源包版本: `{version}`\n"
                    f"- 内含: 图鉴数据库、图标素材、行动轴与计算数据\n"
                    f"- 打包文件: `{asset_name}`\n\n"
                    "应用内「数据包」页面会自动检测手机已安装的游戏并下载安装对应资源包。"
                ),
                "prerelease": False,
                "draft": False,
                "make_latest": "false",
            }
            code, release = gh(token, "POST", f"{API}/repos/{REPO}/releases", body)
            if code not in (200, 201):
                print(f"❌ 创建 Release 失败（{code}）：{release}", file=sys.stderr)
                return 1
            print(f"✅ 已创建 Release {tag}")
        elif code == 200:
            print(f"ℹ️ 复用已有 Release {tag}")
        else:
            print(f"❌ 查询 Release 失败（{code}）：{release}", file=sys.stderr)
            return 1

        release_id = release["id"]
        existing_asset = next(
            (a for a in release.get("assets", []) if a.get("name") == asset_name), None
        )
        if existing_asset and not args.force_upload and existing_asset.get("size") == entry["size"]:
            print(f"ℹ️ 远端已有同名同大小 asset，跳过上传：{asset_name}")
        else:
            if existing_asset:
                dc, _ = gh(token, "DELETE", f"{API}/repos/{REPO}/releases/assets/{existing_asset['id']}")
                if dc not in (200, 204, 404):
                    print(f"⚠️ 删除旧 asset 返回 {dc}")
            data = zip_path.read_bytes()
            upload_url = (
                f"{UPLOADS}/repos/{REPO}/releases/{release_id}/assets?name="
                + urllib.parse.quote(asset_name)
            )
            print(f"🚀 上传 {asset_name}（{len(data) / 1048576:.2f} MB）…")
            code, asset = gh(token, "POST", upload_url, data, "application/zip", timeout=600)
            if code not in (200, 201):
                print(f"❌ 上传失败（{code}）：{asset}", file=sys.stderr)
                return 1
            print(f"✅ 上传完成：{asset.get('browser_download_url') or entry['url']}")

        status = head_ok(entry["url"])
        mark = "✅" if status in (200, 206, 302) else "⚠️"
        print(f"{mark} 回读 {entry['url']} → HTTP {status}")

    build_pack.update_catalog(entries)

    if not args.no_worker:
        print("🔧 重新生成并部署 Worker…")
        rc = subprocess.call([sys.executable, str(ROOT / "scripts" / "build_worker.py")])
        if rc != 0:
            return rc
        rc = subprocess.call([sys.executable, str(ROOT / "scripts" / "deploy_worker.py")])
        if rc != 0:
            return rc
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
