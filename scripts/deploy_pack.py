#!/usr/bin/env python3
"""兼容入口：已合并进 scripts/deploy_release.py。

python scripts/deploy_pack.py --game hsr 等价于
python scripts/deploy_release.py --packs-only --game hsr
（资源包会同时上传 GitHub 与 Gitee 的 pack-* Release，并更新 packs.json / 部署 Worker）
"""

from __future__ import annotations

import sys

import deploy_release


def main() -> int:
    argv = ["--packs-only"] + sys.argv[1:]
    argv = ["--skip-worker" if a == "--no-worker" else a for a in argv]
    return deploy_release.main(argv)


if __name__ == "__main__":
    raise SystemExit(main())
