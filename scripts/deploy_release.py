#!/usr/bin/env python3
"""发布 GameWIKIS 版本：同时上传「软件本体 APK」+「资源包 zip」到 GitHub 与 Gitee。

一条命令完成（默认全流程）：
    1. 构建 Debug APK（可 --skip-build 跳过）与全部资源包 zip
    2. 在 GitHub Release `v<version>` 与 Gitee Release `v<version>` 中上传 APK + 全部资源包
    3. 在 GitHub / Gitee 上创建（或复用）各资源包的独立 Release `pack-<gameId>-<version>` 并上传 zip
    4. 更新 site/update.md（apkUrl=Gitee 主源、apkUrlGithub=GitHub 镜像）并生成 site/update.json
       更新 site/packs.json（url=Gitee 主源、mirrors=[GitHub]）
    5. 重新生成 Worker 并部署（可 --skip-worker 跳过）

用法:
    python scripts/deploy_release.py                     # 全量发布当前版本
    python scripts/deploy_release.py --tag v0.4.0-beta   # 指定 Release 标签
    python scripts/deploy_release.py --skip-build        # 不重新构建 APK
    python scripts/deploy_release.py --packs-only        # 只发资源包（不改版本 Release / APK）
    python scripts/deploy_release.py --skip-github / --skip-gitee
    python scripts/deploy_release.py --game hsr

凭据:
    GitHub: GITHUB_TOKEN / GH_TOKEN，或 local.properties 的 gamewikis.githubToken，
            或 E:/work/m7a/API凭证.md 里的 GitHub PAT（biirekha857-star）
    Gitee:  GITEE_TOKEN，或 local.properties 的 gamewikis.giteeToken，
            或 E:/work/m7a/API凭证.md 的 Gitee 小节（miguan443）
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
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRIPTS = ROOT / "scripts"
SITE = ROOT / "site"

GH_REPO = "biirekha857-star/gamewikis"
GH_API = "https://api.github.com"
GH_UPLOADS = "https://uploads.github.com"

GT_OWNER = "miguan443"
GT_REPO = "gamewikis"
GT_API = "https://gitee.com/api/v5"

API_CRED_FILE = Path("E:/work/m7a/API凭证.md")
DEFAULT_PROPS = ROOT / "local.properties"


# ---------------- 凭据 / 配置 ----------------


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


def read_github_token(props: dict[str, str]) -> str:
    for env in ("GITHUB_TOKEN", "GH_TOKEN"):
        v = os.environ.get(env, "").strip()
        if v:
            return v
    v = props.get("gamewikis.githubToken", "").strip()
    if v:
        return v
    if API_CRED_FILE.exists():
        m = re.search(r"(?:ghp_|github_pat_)[A-Za-z0-9_]+", API_CRED_FILE.read_text(encoding="utf-8", errors="replace"))
        if m:
            return m.group(0)
    return ""


def read_gitee_token(props: dict[str, str]) -> str:
    v = os.environ.get("GITEE_TOKEN", "").strip()
    if v:
        return v
    v = props.get("gamewikis.giteeToken", "").strip()
    if v:
        return v
    if API_CRED_FILE.exists():
        text = API_CRED_FILE.read_text(encoding="utf-8", errors="replace")
        if "## Gitee" in text:
            sec = text.split("## Gitee", 1)[1].split("\n## ", 1)[0]
            m = re.search(r"\b([0-9a-f]{32})\b", sec)
            if m:
                return m.group(1)
    # 兜底：git credential store
    cred = Path.home() / ".git-credentials"
    if cred.exists():
        for line in cred.read_text(encoding="utf-8", errors="replace").splitlines():
            m = re.match(r"https://miguan443:([0-9a-f]{32})@gitee\.com", line.strip())
            if m:
                return m.group(1)
    return ""


# ---------------- 版本信息 ----------------


def gradle_version() -> tuple[str, int]:
    text = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    return (name.group(1) if name else "0.0.0", int(code.group(1)) if code else 0)


def default_tag(version_name: str) -> str:
    """沿用 site/update.md 里当前 apkUrl 的 Release 标签；找不到则用 v<versionName>。"""
    p = SITE / "update.md"
    if p.exists():
        m = re.search(r"/releases/download/([^/\s]+)/", p.read_text(encoding="utf-8", errors="replace"))
        if m:
            return m.group(1)
    return f"v{version_name}"


def is_prerelease(tag: str) -> bool:
    return bool(re.search(r"-(alpha|beta|rc\d*|test)", tag, re.I))


def gitee_url(tag: str, asset_name: str) -> str:
    return f"https://gitee.com/{GT_OWNER}/{GT_REPO}/releases/download/{tag}/{urllib.parse.quote(asset_name)}"


def github_url(tag: str, asset_name: str) -> str:
    return f"https://github.com/{GH_REPO}/releases/download/{tag}/{urllib.parse.quote(asset_name)}"


# ---------------- HTTP ----------------


def http_json(method: str, url: str, headers: dict[str, str], body: dict | bytes | None = None, timeout: int = 120):
    data = None
    if isinstance(body, dict):
        data = json.dumps(body).encode("utf-8")
    elif isinstance(body, bytes):
        data = body
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read()
            return resp.status, (json.loads(raw.decode("utf-8") or "{}") if raw else {})
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except json.JSONDecodeError:
            return exc.code, {"message": raw[:400]}


def head_ok(url: str) -> int:
    try:
        req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "Mozilla/5.0 (compatible; GameWIKIS-deploy-check)"})
        with urllib.request.urlopen(req, timeout=60) as resp:
            return resp.status
    except urllib.error.HTTPError as exc:
        return exc.code
    except Exception:
        return 0


# ---------------- GitHub ----------------


def gh(token: str, method: str, url: str, body: dict | bytes | None = None, ctype: str = "application/json", timeout: int = 120):
    headers = {
        "Authorization": f"Bearer {token}",
        "Accept": "application/vnd.github+json",
        "User-Agent": "GameWIKIS-release",
    }
    if body is not None:
        headers["Content-Type"] = ctype
    return http_json(method, url, headers, body, timeout)


def gh_ensure_release(token: str, tag: str, name: str, body: str, prerelease: bool, make_latest: bool = False) -> dict:
    code, rel = gh(token, "GET", f"{GH_API}/repos/{GH_REPO}/releases/tags/{urllib.parse.quote(tag)}")
    if code == 404:
        payload = {
            "tag_name": tag,
            "target_commitish": "main",
            "name": name,
            "body": body,
            "prerelease": prerelease,
            "draft": False,
            "make_latest": "true" if make_latest else "false",
        }
        code, rel = gh(token, "POST", f"{GH_API}/repos/{GH_REPO}/releases", payload)
        if code not in (200, 201):
            raise RuntimeError(f"GitHub 创建 Release {tag} 失败（{code}）：{rel}")
        print(f"✅ GitHub 已创建 Release {tag}")
        return rel
    if code != 200:
        raise RuntimeError(f"GitHub 查询 Release {tag} 失败（{code}）：{rel}")
    rid = rel["id"]
    code2, rel2 = gh(token, "PATCH", f"{GH_API}/repos/{GH_REPO}/releases/{rid}", {
        "name": name, "body": body, "prerelease": prerelease,
        **({"make_latest": "true"} if make_latest else {}),
    })
    if code2 in (200, 201):
        print(f"ℹ️ GitHub 复用并更新 Release {tag}")
        return rel2
    print(f"ℹ️ GitHub 复用 Release {tag}")
    return rel


def gh_upload_asset(token: str, release: dict, path: Path, asset_name: str, ctype: str, force: bool = False) -> None:
    # 每次上传前刷新一次 assets 列表，避免复用旧 release 对象导致重复上传同名 asset
    code0, fresh = gh(token, "GET", f"{GH_API}/repos/{GH_REPO}/releases/{release['id']}")
    if code0 == 200:
        release = fresh
    existing = next((a for a in release.get("assets", []) if a.get("name") == asset_name), None)
    if existing and not force and existing.get("size") == path.stat().st_size:
        print(f"ℹ️ GitHub 已有同名同大小 asset，跳过：{asset_name}")
        return
    if existing:
        gh(token, "DELETE", f"{GH_API}/repos/{GH_REPO}/releases/assets/{existing['id']}")
    data = path.read_bytes()
    print(f"🚀 GitHub 上传 {asset_name}（{len(data) / 1048576:.2f} MB）…")
    url = f"{GH_UPLOADS}/repos/{GH_REPO}/releases/{release['id']}/assets?name={urllib.parse.quote(asset_name)}"
    code, asset = gh(token, "POST", url, data, ctype, timeout=900)
    if code not in (200, 201):
        raise RuntimeError(f"GitHub 上传 {asset_name} 失败（{code}）：{asset}")
    print(f"✅ GitHub 上传完成：{asset.get('browser_download_url') or github_url(release['tag_name'], asset_name)}")


# ---------------- Gitee ----------------


def gt_form(token: str, method: str, path: str, data: dict | None = None, timeout: int = 60):
    u = GT_API + path
    headers = {"User-Agent": "GameWIKIS-release"}
    if method in ("GET", "DELETE"):
        sep = "&" if "?" in u else "?"
        req_url = u + sep + "access_token=" + urllib.parse.quote(token)
        return http_json(method, req_url, headers, None, timeout)
    d = dict(data or {})
    d["access_token"] = token
    headers["Content-Type"] = "application/x-www-form-urlencoded"
    return http_json(method, u, headers, urllib.parse.urlencode(d).encode("utf-8"), timeout)


def gt_upload_attach(token: str, release_id: int, path: Path, fname: str, timeout: int = 900):
    url = f"{GT_API}/repos/{GT_OWNER}/{GT_REPO}/releases/{release_id}/attach_files"
    bound = b"----gamewikis" + uuid.uuid4().hex.encode()
    data = path.read_bytes()
    body = (
        b"--" + bound + b"\r\nContent-Disposition: form-data; name=\"access_token\"\r\n\r\n"
        + token.encode() + b"\r\n--" + bound
        + b"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
        + fname.encode("utf-8") + b"\"\r\nContent-Type: application/octet-stream\r\n\r\n"
        + data + b"\r\n--" + bound + b"--\r\n"
    )
    headers = {
        "User-Agent": "GameWIKIS-release",
        "Content-Type": "multipart/form-data; boundary=" + bound.decode(),
    }
    return http_json("POST", url, headers, body, timeout)


def gt_list_releases(token: str) -> list[dict]:
    out: list[dict] = []
    for page in range(1, 10):
        code, data = gt_form(token, "GET", f"/repos/{GT_OWNER}/{GT_REPO}/releases?per_page=100&page={page}")
        if code != 200 or not isinstance(data, list) or not data:
            break
        out += data
        if len(data) < 100:
            break
    return out


def gt_ensure_release(token: str, tag: str, name: str, body: str, prerelease: bool) -> dict:
    existing = next((r for r in gt_list_releases(token) if r.get("tag_name") == tag), None)
    if existing:
        rid = existing["id"]
        gt_form(token, "PATCH", f"/repos/{GT_OWNER}/{GT_REPO}/releases/{rid}", {
            "name": name, "body": body, "prerelease": "true" if prerelease else "false",
        })
        print(f"ℹ️ Gitee 复用 Release {tag}")
        return existing
    code, data = gt_form(token, "POST", f"/repos/{GT_OWNER}/{GT_REPO}/releases", {
        "tag_name": tag,
        "target_commitish": "main",
        "name": name,
        "body": body,
        "prerelease": "true" if prerelease else "false",
    }, timeout=120)
    if code not in (200, 201):
        raise RuntimeError(f"Gitee 创建 Release {tag} 失败（{code}）：{data}")
    print(f"✅ Gitee 已创建 Release {tag}")
    return data


def gt_upload_asset(token: str, release: dict, path: Path, asset_name: str, force: bool = False) -> None:
    rid = release["id"]
    code, files = gt_form(token, "GET", f"/repos/{GT_OWNER}/{GT_REPO}/releases/{rid}/attach_files")
    attachments = files if isinstance(files, list) else []
    existing = next((f for f in attachments if f.get("name") == asset_name), None)
    if existing and not force and existing.get("size") == path.stat().st_size:
        print(f"ℹ️ Gitee 已有同名同大小附件，跳过：{asset_name}")
        return
    if existing:
        gt_form(token, "DELETE", f"/repos/{GT_OWNER}/{GT_REPO}/releases/{rid}/attach_files/{existing['id']}")
    print(f"🚀 Gitee 上传 {asset_name}（{path.stat().st_size / 1048576:.2f} MB）…")
    code, asset = gt_upload_attach(token, rid, path, asset_name)
    if code not in (200, 201):
        raise RuntimeError(f"Gitee 上传 {asset_name} 失败（{code}）：{asset}")
    print(f"✅ Gitee 上传完成：{asset.get('browser_download_url') or gitee_url(release['tag_name'], asset_name)}")


# ---------------- 发布内容 ----------------


def version_release_body(version: str, tag: str, apk_name: str, pack_entries: list[dict], zip_names: dict[str, str]) -> str:
    lines = [
        f"GameWIKIS {version}（空壳版）",
        "",
        "- 应用本体不内置游戏数据（APK 约 16 MB），资源包独立发布、独立更新",
        "- 首次启动自动检测手机已安装的游戏，从 Gitee（国内镜像）/ GitHub 下载对应资源包并自动导入",
        "- 「数据包」页支持在线资源包的下载、更新、移除与重新检测；也可手动导入 .db",
        "- 本 Release 同时包含软件本体 APK 与当前资源包，Gitee / GitHub 两处内容一致：",
        f"  - Gitee：{gitee_url(tag, apk_name)}",
        f"  - GitHub：{github_url(tag, apk_name)}",
        "",
    ]
    if pack_entries:
        lines.append("包含的资源包：")
        for e in pack_entries:
            gid = e["gameId"]
            lines.append(f"- {e['gameName']} v{e['packVersion']}：`{zip_names[gid]}`（{e['size'] / 1048576:.1f} MB）")
        lines.append("")
    lines.append("资源包也会单独发布在 pack-* 标签下，供在线更新使用。")
    return "\n".join(lines)


def pack_release_body(entry: dict, zip_name: str) -> str:
    return (
        f"GameWIKIS 资源包（{entry['gameName']}）\n\n"
        f"- gameId: `{entry['gameId']}`\n"
        f"- 资源包版本: `{entry['packVersion']}`\n"
        f"- 内含: 图鉴数据库、图标素材、行动轴与计算数据\n"
        f"- 打包文件: `{zip_name}`（{entry['size'] / 1048576:.1f} MB）\n"
        f"- sha256: `{entry['sha256']}`\n\n"
        f"应用内「数据包」页面会自动检测手机已安装的游戏并下载安装对应资源包。"
    )


def update_update_md(tag: str, apk_name: str) -> None:
    path = SITE / "update.md"
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    g_url = gitee_url(tag, apk_name)
    gh_url = github_url(tag, apk_name)
    found = False
    out: list[str] = []
    for line in lines:
        if line.startswith("apkUrl:"):
            out.append(f"apkUrl: {g_url}")
            out.append(f"apkUrlGithub: {gh_url}")
            found = True
        elif line.startswith("apkUrlGithub:"):
            continue
        else:
            out.append(line)
    if not found:
        raise RuntimeError("site/update.md 缺少 apkUrl 字段")
    path.write_text("\n".join(out) + ("\n" if text.endswith("\n") else ""), encoding="utf-8")
    print(f"📝 已更新 site/update.md（apkUrl → Gitee，apkUrlGithub → GitHub）")


def run_script(name: str, args: list[str] | None = None) -> int:
    return subprocess.call([sys.executable, str(SCRIPTS / name)] + list(args or []))


def base_urls_note():
    print(f"🧭 Gitee 仓库：https://gitee.com/{GT_OWNER}/{GT_REPO}")
    print(f"🧭 GitHub 仓库：https://github.com/{GH_REPO}")


def main(argv: list[str] | None = None) -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="发布 GameWIKIS：APK + 资源包同步上传 GitHub 与 Gitee")
    ap.add_argument("--tag", default="", help="Release 标签（默认沿用 site/update.md 里的标签，如 v0.4.0-beta）")
    ap.add_argument("--skip-build", action="store_true", help="跳过 gradle 构建，直接用现有 APK")
    ap.add_argument("--packs-only", action="store_true", help="只发布资源包（不碰版本 Release 与 APK）")
    ap.add_argument("--game", default="", help="只处理指定 gameId 的资源包（默认全部）")
    ap.add_argument("--skip-github", action="store_true", help="不上传 GitHub")
    ap.add_argument("--skip-gitee", action="store_true", help="不上传 Gitee")
    ap.add_argument("--skip-worker", action="store_true", help="不重新部署 Worker")
    ap.add_argument("--force-upload", action="store_true", help="即使远端资源同名同大小也强制重传")
    ap.add_argument("--props", type=Path, default=DEFAULT_PROPS)
    args = ap.parse_args(argv)

    props = read_props(args.props)
    gh_token = "" if args.skip_github else read_github_token(props)
    gt_token = "" if args.skip_gitee else read_gitee_token(props)
    if not args.skip_github and not gh_token:
        print("❌ 缺少 GitHub Token（GITHUB_TOKEN 或 E:/work/m7a/API凭证.md）", file=sys.stderr)
        return 1
    if not args.skip_gitee and not gt_token:
        print("❌ 缺少 Gitee Token（GITEE_TOKEN 或 E:/work/m7a/API凭证.md 的 Gitee 小节）", file=sys.stderr)
        return 1

    version_name, version_code = gradle_version()
    tag = args.tag.strip() or default_tag(version_name)
    prerelease = is_prerelease(tag)
    print(f"📦 发布版本 v{version_name}（versionCode {version_code}），Release 标签：{tag}")

    # 1. 资源包
    import build_pack

    if args.game:
        game_ids = [args.game]
    else:
        game_ids = sorted(p.name for p in build_pack.SRC.iterdir() if p.is_dir()) if build_pack.SRC.is_dir() else []
    if not game_ids:
        print("❌ packs_src/ 下没有资源包", file=sys.stderr)
        return 1
    entries: list[dict] = []
    zips: dict[str, Path] = {}
    zip_names: dict[str, str] = {}
    for gid in game_ids:
        zip_path, entry = build_pack.build_game(gid)
        zips[gid] = zip_path
        entries.append(entry)
        zip_names[gid] = zip_path.name

    # 2. 软件本体 APK（有发布签名配置时构建 release 包，否则退回 debug）
    apk_name = ""
    apk_path: Path | None = None
    if not args.packs_only:
        signed = (ROOT / "keystore.properties").exists()
        task = "assembleRelease" if signed else "assembleDebug"
        sub = "release/app-release.apk" if signed else "debug/app-debug.apk"
        apk_path = ROOT / "app" / "build" / "outputs" / "apk" / sub
        if not args.skip_build:
            print(f"🔨 构建 {task} APK…")
            gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
            cmd = f'"{gradlew}" {task} --no-daemon' if os.name == "nt" else [str(gradlew), task, "--no-daemon"]
            rc = subprocess.call(cmd, shell=(os.name == "nt"), cwd=str(ROOT))
            if rc != 0:
                print(f"❌ gradle {task} 失败", file=sys.stderr)
                return rc
        if not apk_path.exists():
            print(f"❌ 找不到 APK：{apk_path}", file=sys.stderr)
            return 1
        apk_name = f"GameWIKIS-{tag.lstrip('v')}.apk"
        print(f"📱 APK：{apk_path}（{apk_path.stat().st_size / 1048576:.2f} MB）→ {apk_name}")

    # 3. 版本 Release（APK + 资源包 一起上传）
    if not args.packs_only:
        body = version_release_body(version_name, tag, apk_name, entries, zip_names)
        if not args.skip_github:
            rel = gh_ensure_release(gh_token, tag, f"GameWIKIS v{version_name} 测试版" if prerelease else f"GameWIKIS v{version_name}",
                                    body, prerelease, make_latest=not prerelease)
            gh_upload_asset(gh_token, rel, apk_path, apk_name, "application/vnd.android.package-archive", args.force_upload)
            for e in entries:
                gh_upload_asset(gh_token, rel, zips[e["gameId"]], zip_names[e["gameId"]], "application/zip", args.force_upload)
        if not args.skip_gitee:
            rel = gt_ensure_release(gt_token, tag, f"GameWIKIS v{version_name} 测试版" if prerelease else f"GameWIKIS v{version_name}",
                                    body, prerelease)
            gt_upload_asset(gt_token, rel, apk_path, apk_name, args.force_upload)
            for e in entries:
                gt_upload_asset(gt_token, rel, zips[e["gameId"]], zip_names[e["gameId"]], args.force_upload)

    # 4. 资源包独立 Release（pack-<game>-<version>），供 packs.json 在线更新
    for e in entries:
        gid = e["gameId"]
        ptag = f"pack-{gid}-{e['packVersion']}"
        pname = f"资源包 · {e['gameName']} v{e['packVersion']}"
        pbody = pack_release_body(e, zip_names[gid])
        if not args.skip_github:
            rel = gh_ensure_release(gh_token, ptag, pname, pbody, False)
            gh_upload_asset(gh_token, rel, zips[gid], zip_names[gid], "application/zip", args.force_upload)
        if not args.skip_gitee:
            rel = gt_ensure_release(gt_token, ptag, pname, pbody, False)
            gt_upload_asset(gt_token, rel, zips[gid], zip_names[gid], args.force_upload)

    # 5. 更新站点清单
    if not args.packs_only:
        update_update_md(tag, apk_name)
        if run_script("update_manifest.py") != 0:
            return 1
    build_pack.update_catalog(entries)

    # 6. 校验线上可访问
    print("🔎 校验下载链接：")
    checks: list[tuple[str, str]] = []
    if not args.packs_only:
        if not args.skip_github:
            checks.append(("APK GitHub", github_url(tag, apk_name)))
        if not args.skip_gitee:
            checks.append(("APK Gitee", gitee_url(tag, apk_name)))
    for e in entries:
        gid = e["gameId"]
        ptag = f"pack-{gid}-{e['packVersion']}"
        if not args.skip_gitee:
            checks.append((f"资源包 Gitee {gid}", gitee_url(ptag, zip_names[gid])))
        if not args.skip_github:
            checks.append((f"资源包 GitHub {gid}", github_url(ptag, zip_names[gid])))
    for label, url in checks:
        st = head_ok(url)
        print(f"  {'✅' if st in (200, 206, 302) else '⚠️'} {label}: HTTP {st}  {url}")

    # 7. 部署 Worker
    if not args.skip_worker:
        print("🔧 重新生成并部署 Worker…")
        if run_script("build_worker.py") != 0:
            return 1
        if run_script("deploy_worker.py") != 0:
            return 1

    print("\n🎉 发布完成：")
    base_urls_note()
    if not args.packs_only:
        print(f"  Release {tag}：APK + {len(entries)} 个资源包 已上传")
    for e in entries:
        print(f"  资源包 {e['gameId']} v{e['packVersion']}：sha256={e['sha256'][:16]}…  {e['size'] / 1048576:.2f} MB")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
