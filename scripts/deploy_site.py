#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 site/ 部署到 Cloudflare Pages（项目 gamewikis）。

优先读取环境变量 CLOUDFLARE_API_TOKEN / CLOUDFLARE_ACCOUNT_ID，
其次读取本地 properties 里的 gamewikis.cfDeployToken / gamewikis.cfAccountId / gamewikis.cfProject。

    python scripts/deploy_site.py
    python scripts/deploy_site.py --branch main
"""

from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_PROPS = ROOT / "local.properties"
WRANGLER_SPEC = "wrangler@4.42.0"


def read_props(path: Path) -> dict[str, str]:
    if not path.exists():
        return {}
    out: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if not s or s.startswith("#") or "=" not in s:
            continue
        k, v = s.split("=", 1)
        out[k.strip()] = v.strip()
    return out


def main() -> int:
    ap = argparse.ArgumentParser(description="部署 site/ 到 Cloudflare Pages")
    ap.add_argument("--dir", default="site")
    ap.add_argument("--branch", default="main")
    ap.add_argument("--props", type=Path, default=DEFAULT_PROPS)
    args = ap.parse_args()

    props = read_props(args.props)
    token = os.environ.get("CLOUDFLARE_API_TOKEN") or props.get("gamewikis.cfDeployToken", "")
    account = os.environ.get("CLOUDFLARE_ACCOUNT_ID") or props.get("gamewikis.cfAccountId", "")
    project = props.get("gamewikis.cfProject", "gamewikis")

    if not token:
        print("❌ 缺少 CLOUDFLARE_API_TOKEN（或 local.properties 的 gamewikis.cfDeployToken）")
        return 1
    if not account:
        print("❌ 缺少 CLOUDFLARE_ACCOUNT_ID（或 local.properties 的 gamewikis.cfAccountId）")
        return 1

    site = (ROOT / args.dir).resolve()
    if not site.is_dir():
        print(f"❌ 目录不存在：{site}")
        return 1

    npx = shutil.which("npx")
    if not npx:
        print("❌ 找不到 npx（需要 Node.js）。也可以网页拖拽上传 site/ 目录。")
        return 1

    cmd = [
        npx, "--yes", WRANGLER_SPEC, "pages", "deploy", str(site),
        f"--project-name={project}", f"--branch={args.branch}", "--commit-dirty=true",
    ]
    env = {**os.environ, "CLOUDFLARE_API_TOKEN": token, "CLOUDFLARE_ACCOUNT_ID": account}
    print(f"🚀 上传 {site} → {project}（分支 {args.branch}）")
    return subprocess.run(cmd, env=env).returncode


if __name__ == "__main__":
    raise SystemExit(main())
