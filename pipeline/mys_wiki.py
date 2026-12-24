#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
米游社「开拓者笔记」星铁 Wiki 角色配装数据抓取/解析。

接口: https://act-api-takumi-static.mihoyo.com/common/blackboard/sr_wiki
- /v1/home/content/list?channel_id=18  角色频道 -> 角色条目列表
- /v1/content/info?content_id=xxx     角色页 -> rpg_new_tmp_content.modules
      其中「光锥推荐」「遗器推荐」模块为 richText HTML 表格。

缓存: pipeline/.cache/mys_pages.json
"""
import os, re, json, time, random, html
import requests

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
BASE = "https://act-api-takumi-static.mihoyo.com/common/blackboard/sr_wiki"
CACHE = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "pipeline", ".cache", "mys_pages.json")
SITE = "https://bbs.mihoyo.com/sr/wiki/content/%s/detail"

S = requests.Session()
S.headers.update({
    "User-Agent": UA,
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "zh-CN,zh;q=0.9",
    "Origin": "https://bbs.mihoyo.com",
    "Referer": "https://bbs.mihoyo.com/sr/wiki/",
    "sec-ch-ua": '"Chromium";v="142", "Google Chrome";v="142", "Not?A_Brand";v="24"',
    "sec-ch-ua-mobile": "?0",
    "sec-ch-ua-platform": '"Windows"',
    "Sec-Fetch-Dest": "empty",
    "Sec-Fetch-Mode": "cors",
    "Sec-Fetch-Site": "same-site",
})

IMG_HEADERS = {
    "Accept": "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8",
    "Referer": "https://bbs.mihoyo.com/",
    "Sec-Fetch-Dest": "image",
    "Sec-Fetch-Mode": "no-cors",
    "Sec-Fetch-Site": "same-site",
}

_WARMED = False


def log(*a):
    print(*a, flush=True)


def _jitter(lo, hi):
    """随机区间 [lo, hi]，把节拍打散避免固定间隔被识别。"""
    return lo + (hi - lo) * random.random()


def _ensure_warm():
    """首次联网前先像浏览器一样访问一次页面，带上 Cookie 后再走 API。"""
    global _WARMED
    if _WARMED:
        return
    _WARMED = True
    try:
        S.get("https://bbs.mihoyo.com/sr/wiki/", timeout=20)
        time.sleep(_jitter(0.6, 1.3))
    except Exception:
        pass


def api(path, tries=6, delay=0.9, **params):
    params.setdefault("app_sn", "sr_wiki")
    last = None
    for i in range(tries):
        if i:
            time.sleep(_jitter(1.2, 2.4) * (1 + i))
        else:
            time.sleep(_jitter(0.4, 0.9))
        try:
            r = S.get(BASE + path, params=params, timeout=30)
            if r.status_code == 200:
                d = r.json()
                if d.get("retcode") == 0:
                    return d
                last = "%s %s" % (d.get("retcode"), d.get("message"))
            else:
                last = "http %s" % r.status_code
        except Exception as e:
            last = repr(e)
    raise RuntimeError("mys api failed (%s): %s" % (last, path))


def channel_items(channel_id=18):
    d = api("/v1/home/content/list", channel_id=channel_id)
    node = d["data"]["list"][0]
    return [{"content_id": x["content_id"], "title": x["title"], "icon": x.get("icon") or "",
             "summary": x.get("summary") or "", "alias_name": x.get("alias_name") or ""}
            for x in node.get("list") or []]


CACHE_VER = 3


def load_cache():
    if os.path.exists(CACHE):
        try:
            return json.load(open(CACHE, encoding="utf-8"))
        except Exception:
            pass
    return {"v": CACHE_VER, "entries": [], "lc_entries": [], "pages": {}}


def save_cache(cache):
    os.makedirs(os.path.dirname(CACHE), exist_ok=True)
    json.dump(cache, open(CACHE, "w", encoding="utf-8"), ensure_ascii=False)


def fetch_pages(force=False):
    """抓取全部角色页的「光锥推荐」「遗器推荐」「配队推荐」「角色星魂」「角色晋阶」与头像（带缓存）。"""
    cache = load_cache()
    if force or cache.get("v") != CACHE_VER:
        cache = {"v": CACHE_VER, "entries": [], "lc_entries": [], "pages": {}}
    entries = channel_items(18)
    lc_entries = channel_items(19)
    cache["entries"] = entries
    cache["lc_entries"] = lc_entries
    pages = cache.get("pages", {})
    todo = [e for e in entries if str(e["content_id"]) not in pages]
    log("mys entries=%d lc_entries=%d cached=%d todo=%d" % (len(entries), len(lc_entries), len(entries) - len(todo), len(todo)))
    wanted = ("光锥推荐", "遗器推荐", "配队推荐", "角色星魂")
    for idx, e in enumerate(todo):
        cid = e["content_id"]
        try:
            d = api("/v1/content/info", content_id=cid)
            c = (d.get("data") or {}).get("content") or {}
            r = c.get("rpg_new_tmp_content") or {}
            mods = {}
            ascension = []
            for m in r.get("modules") or []:
                nm = m.get("name") or ""
                if nm in wanted:
                    raw = ""
                    for comp in m.get("components") or []:
                        if comp.get("componentId") == "character_rich":
                            try:
                                raw = json.loads(comp.get("data") or "{}").get("richText", "")
                            except Exception:
                                raw = ""
                    if raw:
                        mods[nm] = raw
                elif nm == "角色晋阶":
                    for comp in m.get("components") or []:
                        if comp.get("componentId") == "role_ascension":
                            try:
                                ascension = json.loads(comp.get("data") or "{}").get("list") or []
                            except Exception:
                                ascension = []
            if not r and c.get("content"):
                mods["_content"] = c.get("content") or ""
            pages[str(cid)] = {
                "content_id": cid,
                "title": c.get("title") or e.get("title") or "",
                "mtime": c.get("mtime") or 0,
                "userInfo": (r.get("base") or {}).get("userInfo") or {},
                "modules": mods,
                "ascension": ascension,
            }
        except Exception as ex:
            log("  fetch fail", cid, e.get("title"), ex)
        if (idx + 1) % 10 == 0:
            cache["pages"] = pages
            save_cache(cache)
            log("  fetched %d/%d" % (idx + 1, len(todo)))
    cache["pages"] = pages
    save_cache(cache)
    log("mys pages saved:", len(pages))
    return cache


# ---------------- HTML 解析 ----------------

TAG_RE = re.compile(r"<[^>]+>")
TR_RE = re.compile(r"<tr[^>]*>(.*?)</tr>", re.S | re.I)
TD_RE = re.compile(r"<t[dh][^>]*>(.*?)</t[dh]>", re.S | re.I)
STAR_RE = re.compile(r"★")
PLACEHOLDER_KW = ("先关隐藏", "光锥名加链接", "光锥技能，叠影数值", "填写")


def cell_text(cell):
    s = re.sub(r"</(p|h\d|li|div|br)>", "\n", cell, flags=re.I)
    s = re.sub(r"<br\s*/?>", "\n", s, flags=re.I)
    s = TAG_RE.sub("", s)
    s = html.unescape(s).replace("\xa0", " ")
    lines = [re.sub(r"[ \t]+", " ", ln).strip() for ln in s.splitlines()]
    return "\n".join(x for x in lines if x)


def table_rows(rich):
    out = []
    for tr in TR_RE.findall(rich):
        cells = [cell_text(td) for td in TD_RE.findall(tr)]
        out.append(cells)
    return out


def star_count(s):
    return len(re.findall(r"★", s))


def _img_url(cell_html):
    m = re.search(r'data-image-url="([^"]+)"', cell_html)
    if not m:
        m = re.search(r'<img[^>]+src="([^"]+)"', cell_html)
    return html.unescape(m.group(1)) if m else ""


def is_placeholder(rich):
    if not rich or len(rich.strip()) < 40:
        return True
    if "<table" not in rich.lower():
        return True
    txt = cell_text(rich)
    return any(k in txt for k in PLACEHOLDER_KW)


def link_name(cell):
    """光锥名（取 <a> 文本 + 对应 content id）。"""
    m = re.search(r'<a[^>]+href="([^"]*?/wiki/content/(\d+)/detail[^"]*)"[^>]*>(.*?)</a>', cell, re.S)
    if not m:
        return "", ""
    name = cell_text(m.group(3))
    return name, m.group(2)


def parse_lightcones(rich):
    """解析「光锥推荐」表：每 4 行一组（图+名称 / 生攻防 / 推荐度★ / 技能名+说明）。"""
    rows = table_rows(rich)
    if not rows:
        return []
    text_all = cell_text(rich)
    if any(k in text_all for k in PLACEHOLDER_KW):
        return []
    # 逐 rows 扫描：含链接名 + 推荐度
    out = []
    cur = None
    for idx, cells in enumerate(rows):
        # 找到名字
        raw_tr = TR_RE.findall(rich)[idx] if idx < len(TR_RE.findall(rich)) else ""
        name, wiki_id = "", ""
        for c_html in TD_RE.findall(raw_tr):
            nm, wid = link_name(c_html)
            if nm:
                name, wiki_id = nm, wid
                break
        joined = " ".join(cells)
        if name:
            if cur:
                out.append(cur)
            cur = {"name": name, "wikiId": wiki_id, "rating": 0, "stats": "", "skillName": "",
                   "skillDesc": "", "icon": _img_url(raw_tr)}
            continue
        if cur is None:
            continue
        if "推荐度" in joined or re.fullmatch(r"[★☆\s]+", joined.strip()):
            m = re.search(r"([★☆]+)", joined)
            if m:
                cur["rating"] = max(star_count(m.group(1)), 1)
            continue
        if re.search(r"生\s*\d+", joined):
            cur["stats"] = re.sub(r"\s+", " ", joined).strip()
            continue
        # 技能名 + 描述
        if len(rows[idx]) > 0 and not cur["skillDesc"] and len(joined) > 4:
            raw_cells = TD_RE.findall(raw_tr)
            h3 = ""
            for c_html in raw_cells:
                m = re.search(r"<h3[^>]*>(.*?)</h3>", c_html, re.S)
                if m:
                    h3 = cell_text(m.group(1)).strip()
                    break
            body = cell_text(raw_cells[-1]) if raw_cells else ""
            if h3 and body.startswith(h3):
                body = body[len(h3):].strip()
            cur["skillName"] = h3
            cur["skillDesc"] = body
    if cur:
        out.append(cur)
    # 过滤无效（无名称/无推荐度都保留名），按出现顺序
    return [x for x in out if x["name"]]


def parse_relics(rich):
    """解析「遗器推荐」表：隧洞遗器/位面饰品/推荐指数/主词条/副词条（可能多套）。"""
    if is_placeholder(rich):
        return []
    rows = table_rows(rich)
    blocks = []
    cur = None
    for cells in rows:
        if not cells:
            continue
        label = cells[0].strip()
        val = cells[1].strip() if len(cells) > 1 else ""
        if label.startswith("隧洞遗器"):
            if cur and (cur["tunnel"] or cur["planet"]):
                blocks.append(cur)
            cur = {"tunnel": "", "planet": "", "rating": 0, "main": [], "sub": ""}
        if cur is None:
            continue
        if label.startswith("隧洞遗器"):
            cur["tunnel"] = re.sub(r"\s+", " ", val)
        elif label.startswith("位面饰品"):
            cur["planet"] = re.sub(r"\s+", " ", val)
        elif "推荐指数" in label:
            cur["rating"] = star_count(val or label)
        elif "主词条" in label:
            cur["main"] = [re.sub(r"\s+", " ", x) for x in val.splitlines() if x.strip()]
        elif "副词条" in label:
            cur["sub"] = re.sub(r"\s+", " ", val)
    if cur and (cur["tunnel"] or cur["planet"]):
        blocks.append(cur)
    return blocks


def parse_eidolons(rich):
    """解析「角色星魂」表：成对行（图标+【n】名称 / 说明）。"""
    if not rich or "<table" not in rich:
        return []
    out, cur = [], None
    for tr in TR_RE.findall(rich):
        cells = re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", tr, re.S)
        texts = [cell_text(c) for c in cells]
        joined = " ".join(t for t in texts if t).strip()
        if not joined:
            continue
        first = joined.splitlines()[0]
        m = re.match(r"【\s*(\d)\s*】\s*(.+)", first)
        if m and len(cells) >= 2:
            cur = {"idx": int(m.group(1)), "name": m.group(2).strip(),
                   "icon": _img_url(cells[0]), "description": ""}
            out.append(cur)
        elif cur is not None and not cur["description"]:
            cur["description"] = re.sub(r"\s*\n\s*", " ", joined).strip()
    # 按 idx 去重
    seen, dedup = set(), []
    for x in out:
        if x["idx"] not in seen:
            seen.add(x["idx"])
            dedup.append(x)
    return dedup


TEAM_GENERIC = {"主c", "副c", "辅助", "生存", "奶", "任意", "任意主c", "任意副c", "任意辅助",
                "任意生存", "任意奶", "欢愉角色", "记忆角色", "dot"}


def _tidy_member(txt):
    """同名文本相邻重复（HTML 双 span）折叠：ABAB -> AB。"""
    txt = txt.strip()
    for _ in range(3):
        n = len(txt)
        if n >= 4 and n % 2 == 0 and txt[:n // 2] == txt[n // 2:]:
            txt = txt[:n // 2]
        else:
            break
    return txt.strip()


def parse_teams(rich):
    """解析「配队推荐」表：首行是定位（主C/辅助/生存…），每列往下是候选角色。"""
    if not rich or "<table" not in rich:
        return []
    trs = TR_RE.findall(rich)
    if len(trs) < 2:
        return []

    def cells(tr):
        return [cell_text(c) for c in re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", tr, re.S)]

    header = [re.sub(r"\s+", " ", c).strip() for c in cells(trs[0])]
    if not any(header):
        return []
    cols = [[] for _ in header]
    for tr in trs[1:]:
        cs = cells(tr)
        for i, c in enumerate(cs[:len(header)]):
            txt = re.sub(r"\s+", " ", c).strip()
            if not txt:
                continue
            tokens = [_tidy_member(x) for x in re.split(r"[\s/、,，]+", txt)]
            # 无分隔符重复整串（如 开拓者•记忆开拓者•记忆）
            fixed = []
            for tok in tokens:
                if not tok:
                    continue
                low = tok.lower()
                if low in TEAM_GENERIC or tok.startswith("任意") or tok.startswith("所有"):
                    continue
                fixed.append(tok)
            if not fixed:
                continue
            # 若整格重复整串且未隔开，_tidy_member 已折叠
            for nm in fixed:
                if nm and nm not in cols[i]:
                    cols[i].append(nm)
    out = []
    for role, members in zip(header, cols):
        if role and members:
            out.append({"role": role, "members": members})
    return out


def parse_loadout(page):
    mods = page.get("modules") or {}
    lcs = parse_lightcones(mods.get("光锥推荐", ""))
    relics = parse_relics(mods.get("遗器推荐", ""))
    eidolons = [e for e in parse_eidolons(mods.get("角色星魂", ""))
                if "先关隐藏" not in e["name"] and "星魂名" not in e["name"]
                and "先关隐藏" not in e["description"]]
    if len(eidolons) < 6:
        eidolons = []  # 占位模板/未填完整
    teams = parse_teams(mods.get("配队推荐", ""))
    if not lcs and not relics and not eidolons and not teams:
        return None
    return {
        "title": page.get("title", ""),
        "contentId": page.get("content_id"),
        "icon": (page.get("userInfo") or {}).get("icon", ""),
        "lightcones": lcs,
        "relics": relics,
        "eidolons": eidolons,
        "teams": teams,
    }


def parse_base_stats(ascension):
    """解析「角色晋阶」模块：80 级面板 + 各晋阶级前后数值（供面板计算/配速）。"""
    if not ascension:
        return None
    out = {"hp": 0, "atk": 0, "def": 0, "spd": 0, "energy": 0, "traceBonus": "",
           "base1": {}, "breakpoints": []}
    _KEY = {"生命值": "hp", "攻击力": "atk", "防御力": "def", "速度": "spd"}
    _PRE = {"晋阶前生命值": ("hp", 0), "晋阶前攻击力": ("atk", 0), "晋阶前防御力": ("def", 0)}
    _POST = {"晋阶后生命值": ("hp", 0), "晋阶后攻击力": ("atk", 0), "晋阶后防御力": ("def", 0)}
    for tab in ascension:
        name = (tab.get("tabName") or "").strip()
        attrs = tab.get("attr") or []
        if name == "80级属性":
            for a in attrs:
                k, v = a.get("key") or "", (a.get("value") or [""])[0]
                v = str(v).strip()
                if k in _KEY:
                    try:
                        out[_KEY[k]] = int(re.sub(r"[^\d]", "", v) or 0)
                    except Exception:
                        pass
                elif "行迹加成" in k:
                    out["traceBonus"] = v
                elif "能量" in k or "能量" in v:
                    m = re.search(r"(\d+)", v)
                    if m:
                        out["energy"] = int(m.group(1))
        elif name.startswith("1级属性"):
            for a in attrs:
                k, v = a.get("key") or "", (a.get("value") or [""])[0]
                num = re.sub(r"[^\d]", "", str(v))
                if k in _KEY and num:
                    out["base1"][_KEY[k]] = int(num)
        else:
            m = re.match(r"(\d+)级晋阶", name)
            if not m:
                continue
            lv = int(m.group(1))
            pre, post = {}, {}
            for a in attrs:
                k, v = a.get("key") or "", (a.get("value") or [""])[0]
                num = re.sub(r"[^\d]", "", str(v))
                if not num:
                    continue
                if k in _PRE:
                    pre[_PRE[k][0]] = int(num)
                elif k in _POST:
                    post[_POST[k][0]] = int(num)
            if pre or post:
                out["breakpoints"].append({"level": lv, "pre": pre, "post": post})
    out["breakpoints"].sort(key=lambda b: b["level"])
    if out["hp"] <= 0 and not out["breakpoints"]:
        return None
    return out


def fetch_taxonomy_entries(cache=None):
    """抓遗器频道(30)与材料/道具频道(20/55/54/158/36/53)的条目与图标 URL，写入缓存。"""
    cache = cache or load_cache()
    cache["set_entries"] = channel_items(30)
    mats, seen = [], set()
    for ch in (20, 55, 54, 158, 36, 53):
        try:
            for x in channel_items(ch):
                key = (x["content_id"], x["title"])
                if key in seen:
                    continue
                seen.add(key)
                mats.append(x)
        except Exception as ex:
            log("taxonomy channel fail", ch, ex)
    cache["mat_entries"] = mats
    save_cache(cache)
    log("taxonomy entries: sets=%d mats=%d" % (len(cache["set_entries"]), len(mats)))
    return cache


# ---------------- 图标资源（压缩后放入 assets/wiki_icons） ----------------

import hashlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")


def icon_asset(kind, raw):
    """图标资产相对路径：kind + md5 前 12 位，扩展名 webp。"""
    key = hashlib.md5(("%s:%s" % (kind, raw)).encode("utf-8")).hexdigest()[:12]
    return "wiki_icons/%s_%s.webp" % (kind, key)


def sync_icons(jobs, log=log):
    """下载缺失图标并压缩为 webp 缩略图。jobs: [(asset_path, url, max_size)]。"""
    from io import BytesIO
    from PIL import Image

    os.makedirs(os.path.join(ASSETS, "wiki_icons"), exist_ok=True)
    uniq = {}
    for path, url, size in jobs:
        if path and url and path not in uniq:
            uniq[path] = (url, size)
    todo = [(p, u, s) for p, (u, s) in uniq.items() if not os.path.exists(os.path.join(ASSETS, p))]
    log("icons: total=%d existing=%d todo=%d" % (len(uniq), len(uniq) - len(todo), len(todo)))
    ok = fail = 0
    _ensure_warm()
    for i, (path, url, size) in enumerate(todo):
        time.sleep(_jitter(0.3, 0.7))
        try:
            r = S.get(url, headers=IMG_HEADERS, timeout=40)
            r.raise_for_status()
            im = Image.open(BytesIO(r.content))
            if im.mode != "RGBA":
                im = im.convert("RGBA")
            im.thumbnail((size, size), Image.LANCZOS)
            im.save(os.path.join(ASSETS, path), "WEBP", quality=80, method=4)
            ok += 1
        except Exception as e:
            fail += 1
            log("  icon fail", path, url[:90], repr(e)[:90])
            time.sleep(_jitter(1.5, 3.0))
        if (i + 1) % 50 == 0:
            log("  icons %d/%d" % (i + 1, len(todo)))
    log("icons done: ok=%d fail=%d" % (ok, fail))
    return fail == 0


def load_all_loadouts(force=False):
    cache = load_cache()
    if force or not cache.get("pages"):
        cache = fetch_pages(force=force)
    result = {}
    for cid, page in cache.get("pages", {}).items():
        lo = parse_loadout(page)
        if lo:
            result[page.get("title") or cid] = lo
    return result


if __name__ == "__main__":
    c = fetch_pages()
    lo = load_all_loadouts()
    log("characters with loadout:", len(lo))
    for t in ("卡芙卡", "黑天鹅", "花火", "黄泉", "景元"):
        x = lo.get(t)
        if not x:
            log("  ", t, "NONE")
            continue
        log("  == %s: 光锥 %d -> %s | 遗器块 %d" % (
            t, len(x["lightcones"]),
            ["%s(%d★)" % (l["name"], l["rating"]) for l in x["lightcones"][:6]],
            len(x["relics"])))
        for r in x["relics"][:1]:
            log("     隧洞:", r["tunnel"][:60], "| 位面:", r["planet"][:40], "| 主词条:", r["main"][:4], "| 副词条:", r["sub"][:30])
