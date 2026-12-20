#!/usr/bin/env python3
"""部署 Worker 到 Cloudflare Workers（不需要 Node / wrangler）。

    python scripts/deploy_worker.py            # 生成 + 上传 + 开 workers.dev + 回读校验
    python scripts/deploy_worker.py --check    # 只看线上现状，不上传
    python scripts/deploy_worker.py --no-subdomain   # 不动 workers.dev 子域

凭据（按顺序取，先环境变量后 local.properties）：
    CLOUDFLARE_API_TOKEN / gamewikis.cfApiToken    需要 Account / Workers Scripts / Edit
    CLOUDFLARE_ACCOUNT_ID / gamewikis.cfAccountId
    gamewikis.workerName         默认 gamewikis
    gamewikis.workersDevSubdomain 可选，想占用的 workers.dev 子域

APK 和资源包体积远超 Workers 单文件限制，安装包 / 资源包走 GitHub Release，
这里只放几 KB 的公告、更新清单和资源包索引。
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_PROPS = ROOT / "local.properties"
API = "https://api.cloudflare.com/client/v4"
COMPAT_DATE = "2026-12-17"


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


class Api:
    def __init__(self, token: str) -> None:
        self.token = token

    def call(
        self,
        method: str,
        path: str,
        body: bytes | None = None,
        content_type: str | None = None,
    ) -> dict:
        req = urllib.request.Request(
            API + path,
            data=body,
            method=method,
            headers={"Authorization": f"Bearer {self.token}"},
        )
        if content_type:
            req.add_header("Content-Type", content_type)
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                return json.loads(resp.read().decode("utf-8") or "{}")
        except urllib.error.HTTPError as exc:
            raw = exc.read().decode("utf-8", errors="replace")
            try:
                return json.loads(raw)
            except json.JSONDecodeError:
                return {"success": False, "errors": [{"message": raw[:300]}]}


def multipart(fields: dict[str, tuple[str, bytes, str]]) -> tuple[bytes, str]:
    boundary = "----gamewikis" + uuid.uuid4().hex
    chunks: list[bytes] = []
    for name, (filename, data, ctype) in fields.items():
        chunks.append(f"--{boundary}\r\n".encode())
        chunks.append(
            f'Content-Disposition: form-data; name="{name}"; filename="{filename}"\r\n'.encode()
        )
        chunks.append(f"Content-Type: {ctype}\r\n\r\n".encode())
        chunks.append(data)
        chunks.append(b"\r\n")
    chunks.append(f"--{boundary}--\r\n".encode())
    return b"".join(chunks), f"multipart/form-data; boundary={boundary}"


def errors_of(resp: dict) -> str:
    errs = resp.get("errors") or []
    if not errs:
        return "未知错误"
    return "；".join(str(e.get("message") or e) for e in errs)


def fetch_text(url: str) -> tuple[int, str]:
    req = urllib.request.Request(
        url,
        headers={
            "Cache-Control": "no-cache",
            # 默认的 Python-urllib UA 会被站点的防火墙直接 403，换成普通 UA
            "User-Agent": "Mozilla/5.0 (compatible; GameWIKIS-deploy-check)",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read().decode("utf-8", errors="replace")
    except Exception as exc:  # 网络层错误
        return 0, str(exc)


def main() -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass

    ap = argparse.ArgumentParser(description="部署 GameWIKIS Worker")
    ap.add_argument("--props", type=Path, default=DEFAULT_PROPS)
    ap.add_argument("--name", default="", help="Worker 名称，默认读 gamewikis.workerName")
    ap.add_argument("--check", action="store_true", help="只查看线上现状")
    ap.add_argument("--no-subdomain", action="store_true", help="不改 workers.dev 子域")
    args = ap.parse_args()

    props = read_props(args.props)
    token = os.environ.get("CLOUDFLARE_API_TOKEN") or props.get("gamewikis.cfApiToken", "")
    account = os.environ.get("CLOUDFLARE_ACCOUNT_ID") or props.get("gamewikis.cfAccountId", "")
    name = args.name or props.get("gamewikis.workerName", "gamewikis")
    wanted_sub = props.get("gamewikis.workersDevSubdomain", "gamewikis")

    if not token:
        print("❌ 缺少 CLOUDFLARE_API_TOKEN（或 local.properties 的 gamewikis.cfApiToken）")
        return 1
    if not account:
        print("❌ 缺少 CLOUDFLARE_ACCOUNT_ID（或 local.properties 的 gamewikis.cfAccountId）")
        return 1

    api = Api(token)

    subdomain = ""
    resp = api.call("GET", f"/accounts/{account}/workers/subdomain")
    if resp.get("success"):
        subdomain = (resp.get("result") or {}).get("subdomain") or ""

    if args.check:
        print(f"Worker：{name}")
        print(f"workers.dev 子域：{subdomain or '（未启用）'}")
        if subdomain:
            code, body = fetch_text(f"https://{subdomain}.workers.dev/update.md")
            print(f"GET /update.md → {code}，{len(body)} 字符")
            print(body[:200])
        return 0

    # 1. 生成脚本
    import build_worker  # 同目录脚本

    rc = build_worker.main()
    if rc != 0:
        return rc
    script_path = ROOT / "worker" / "index.js"
    script = script_path.read_bytes()

    # 2. 上传
    metadata = {
        "main_module": "index.js",
        "compatibility_date": COMPAT_DATE,
        "observability": {"enabled": True},
    }
    body, ctype = multipart(
        {
            "metadata": ("metadata.json", json.dumps(metadata).encode(), "application/json"),
            "index.js": ("index.js", script, "application/javascript+module"),
        }
    )
    print(f"🚀 上传 {script_path.name}（{len(script) / 1024:.1f} KB）→ Worker `{name}`")
    resp = api.call("PUT", f"/accounts/{account}/workers/scripts/{name}", body, ctype)
    if not resp.get("success"):
        print(f"❌ 上传失败：{errors_of(resp)}")
        return 1
    print("✅ 脚本已上传")

    # 3. workers.dev 子域（国内不互通；配了自定义域名就跳过）
    public_base = props.get("gamewikis.publicBase", "").strip()
    if not args.no_subdomain and not public_base:
        if not subdomain:
            resp = api.call(
                "PUT",
                f"/accounts/{account}/workers/subdomain",
                json.dumps({"subdomain": wanted_sub}).encode(),
                "application/json",
            )
            if resp.get("success"):
                subdomain = (resp.get("result") or {}).get("subdomain") or wanted_sub
                print(f"✅ 已启用 workers.dev 子域：{subdomain}")
            else:
                print(f"⚠️ 启用 workers.dev 子域失败：{errors_of(resp)}")
        if subdomain:
            resp = api.call(
                "PUT",
                f"/accounts/{account}/workers/scripts/{name}/subdomain",
                json.dumps({"enabled": True, "previews_enabled": False}).encode(),
                "application/json",
            )
            if resp.get("success"):
                print("✅ 已开启 workers.dev 路由")
            else:
                print(f"⚠️ 开启 workers.dev 路由失败：{errors_of(resp)}")

    # 校验优先走自定义域名：workers.dev 在国内不互通，用它验没意义
    base = public_base or (f"https://{name}.{subdomain}.workers.dev/" if subdomain else "")
    if not base:
        print("⚠️ 既没有 workers.dev 子域也没有自定义域名，部署后无法访问")
        return 0
    if not base.endswith("/"):
        base += "/"
    # 4. 回读校验：wrangler/API 报成功不代表用户能看到新内容
    print(f"🔍 回读校验 {base}")
    ok = True
    for path in ("update.md", "update.json", "announcement_zh.md", "announcement_en.md", "packs.json"):
        code, text = fetch_text(base + path)
        status = "✅" if code == 200 and text.strip() else "❌"
        if status == "❌":
            ok = False
        print(f"  {status} /{path} → {code}，{len(text)} 字符")

    print()
    if ok:
        print(f"站点地址：{base}")
        print("把 AppLinks.SITE_BASE 改成上面这个地址，然后重新构建 APK。")
    else:
        print("⚠️ 部分文件回读失败。若是首次部署，CDN 生效可能需要几十秒，稍后再跑 --check。")
    return 0 if ok else 2


if __name__ == "__main__":
    raise SystemExit(main())
