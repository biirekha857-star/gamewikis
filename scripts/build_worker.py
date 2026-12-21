#!/usr/bin/env python3
"""把 site/ 下的公告与更新清单打包进 Worker 脚本。

    python scripts/build_worker.py           # 生成 worker/index.js
    python scripts/build_worker.py --check   # 只校验 site/ 是否齐全

为什么用「内容内嵌」而不是 Workers Static Assets：静态资源上传接口要求
先交文件清单和哈希，自己拼容易出错；这几个文件一共几 KB，直接写进脚本
最省事，部署也只要一次 PUT。
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
TEMPLATE = ROOT / "scripts" / "worker_template.js"
OUTPUT = ROOT / "worker" / "index.js"
PLACEHOLDER = "/*__FILES__*/ {}"

# 只有这些后缀会进 Worker，避免把编辑器临时文件带上线
ALLOWED = {".md", ".json", ".txt", ".html", ".svg"}

REQUIRED = ("update.md", "update.json", "announcement_zh.md")


def collect() -> dict[str, str]:
    if not SITE.is_dir():
        raise SystemExit(f"❌ 找不到目录 {SITE}")
    files: dict[str, str] = {}
    for path in sorted(SITE.rglob("*")):
        if not path.is_file() or path.suffix.lower() not in ALLOWED:
            continue
        rel = path.relative_to(SITE).as_posix()
        files[rel] = path.read_text(encoding="utf-8")
    return files


def main() -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass

    ap = argparse.ArgumentParser(description="生成 worker/index.js")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    args = ap.parse_args()

    files = collect()
    missing = [name for name in REQUIRED if name not in files]
    if missing:
        print("❌ site/ 缺少文件：" + "、".join(missing), file=sys.stderr)
        return 1

    if not TEMPLATE.exists():
        print(f"❌ 找不到模板 {TEMPLATE}", file=sys.stderr)
        return 1

    template = TEMPLATE.read_text(encoding="utf-8")
    if PLACEHOLDER not in template:
        print(f"❌ 模板里找不到占位符 `{PLACEHOLDER}`", file=sys.stderr)
        return 1

    payload = json.dumps(files, ensure_ascii=False, indent=2)
    output = template.replace(PLACEHOLDER, payload)

    if args.check:
        print("✅ site/ 文件齐全：" + "、".join(files))
        return 0

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(output, encoding="utf-8")
    total = sum(len(v) for v in files.values())
    print(
        f"✅ 生成 {OUTPUT.relative_to(ROOT)}：{len(files)} 个文件 / {total} 字符"
        f"（{OUTPUT.stat().st_size / 1024:.1f} KB）"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
