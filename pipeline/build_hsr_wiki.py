#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
崩坏：星穹铁道 BWIKI -> 统一 schema SQLite 数据包 (hsr_wiki.db)

用法:
    python pipeline/build_hsr_wiki.py            # 抓取(带缓存) + 解析 + 生成 db + 拷贝到 assets

缓存目录: pipeline/.cache/  (wikitext 原文, 可删除重抓)
输出:     packs_src/hsr/hsr_wiki.db（由 scripts/build_pack.py 打包后发布到 GitHub Releases）
数据源:   https://wiki.biligame.com/sr/  (MediaWiki API, 只读公开页面)
"""
import os, sys, json, re, time, random, sqlite3, hashlib, html
from datetime import datetime, timezone, timedelta

import requests
from pypinyin import lazy_pinyin, Style

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(ROOT, "pipeline", ".cache")
PAGES_CACHE = os.path.join(CACHE, "pages.json")
OUT_DB = os.path.join(ROOT, "packs_src", "hsr", "hsr_wiki.db")

API = "https://wiki.biligame.com/sr/api.php"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
REF = "https://wiki.biligame.com/sr/%E9%A6%96%E9%A1%B5"

GAME_ID = "hsr"
GAME_NAME = "崩坏：星穹铁道"
SHORT_NAME = "星铁"
PACK_VERSION = "2026.12.24.1"
SCHEMA_VERSION = 7
SOURCE = "BWIKI · 崩坏：星穹铁道WIKI"
SOURCE_URL = "https://wiki.biligame.com/sr/"
PACKAGE_NAMES = "com.miHoYo.hkrpg,com.miHoYo.hkrpg.bilibili,com.HoYoverse.hkrpgoversea"

CATEGORIES = {
    "characters": "角色",
    "equipment": "光锥",
    "sets_tunnel": "隧洞遗器",
    "sets_planet": "位面饰品",
    "materials": "材料",
    "guides": "角色攻略",
}

SESSION = requests.Session()
SESSION.headers.update({
    "User-Agent": UA,
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "zh-CN,zh;q=0.9",
    "Referer": REF,
    "sec-ch-ua": '"Chromium";v="142", "Google Chrome";v="142", "Not?A_Brand";v="24"',
    "sec-ch-ua-mobile": "?0",
    "sec-ch-ua-platform": '"Windows"',
    "Sec-Fetch-Dest": "empty",
    "Sec-Fetch-Mode": "cors",
    "Sec-Fetch-Site": "same-origin",
})


def log(*a):
    print(*a, flush=True)


def _jitter(lo, hi):
    """随机区间 [lo, hi]，用于把请求节拍打散，避免固定间隔被识别。"""
    return lo + (hi - lo) * random.random()


def api(params, tries=8, delay=1.2):
    p = {"format": "json", "formatversion": "2"}
    p.update(params)
    last = None
    for i in range(tries):
        if i:
            time.sleep(_jitter(1.5, 2.6) * (1 + i * 0.7))
        else:
            time.sleep(_jitter(0.8, 1.6))
        try:
            r = SESSION.get(API, params=p, timeout=45)
            ct = r.headers.get("content-type", "")
            if r.status_code == 200 and "json" in ct:
                return r.json()
            last = "%s/%s" % (r.status_code, len(r.content))
        except Exception as e:
            last = repr(e)
    raise RuntimeError("API failed (%s): %r" % (last, params))


def warm():
    try:
        SESSION.get(REF, timeout=20)
        time.sleep(_jitter(0.6, 1.4))
    except Exception:
        pass


# ---------------- 1. 页面列表 ----------------

def category_members(cat):
    out, cont = [], None
    while True:
        p = {
            "action": "query",
            "list": "categorymembers",
            "cmtitle": "Category:" + cat,
            "cmlimit": "500",
            "cmnamespace": "0",
        }
        if cont:
            p["cmcontinue"] = cont
        d = api(p)
        out += [m["title"] for m in d.get("query", {}).get("categorymembers", [])]
        cont = d.get("continue", {}).get("cmcontinue")
        if not cont:
            break
    return out


# ---------------- 2. 抓取 wikitext(带缓存) ----------------

def fetch_all(titles):
    os.makedirs(CACHE, exist_ok=True)
    cache = {}
    if os.path.exists(PAGES_CACHE):
        cache = json.load(open(PAGES_CACHE, encoding="utf-8"))
    todo = [t for t in titles if t not in cache or not cache[t]]
    log("pages total=%d, cached=%d, todo=%d" % (len(titles), len(titles) - len(todo), len(todo)))
    batch_size = 30
    for i in range(0, len(todo), batch_size):
        batch = todo[i:i + batch_size]
        d = api({
            "action": "query",
            "titles": "|".join(batch),
            "prop": "revisions",
            "rvprop": "content",
            "rvslots": "main",
            "redirects": "1",
        }, delay=1.5)
        norm = {}
        for n in d.get("query", {}).get("normalized", []):
            norm[n["from"]] = n["to"]
        redir = {}
        for r in d.get("query", {}).get("redirects", []):
            redir[r["from"]] = r["to"]
        got = {}
        for pg in d.get("query", {}).get("pages", []):
            if pg.get("missing"):
                continue
            try:
                got[pg["title"]] = pg["revisions"][0]["slots"]["main"]["content"]
            except Exception:
                pass
        for t in batch:
            # 跟随 normalized / redirect 找到最终标题
            t2 = norm.get(t, t)
            t3 = redir.get(t2, t2)
            text = got.get(t3) or got.get(t2) or got.get(t)
            if text is not None:
                cache[t] = text
        log("  fetched batch %d/%d (got %d)" % (i // batch_size + 1, (len(todo) + batch_size - 1) // batch_size, len(got)))
        json.dump(cache, open(PAGES_CACHE, "w", encoding="utf-8"), ensure_ascii=False)
    missing = [t for t in titles if t not in cache or not cache[t]]
    if missing:
        log("missing after batch:", missing[:20], "count", len(missing))
    return cache


# ---------------- 3. 模板解析与清洗 ----------------

COMMENT_RE = re.compile(r"<!--.*?-->", re.S)


def strip_comments(s):
    return COMMENT_RE.sub("", s)


def top_templates(text):
    """迭代顶层 {{...}} 块(跳过注释)。"""
    out = []
    i, n = 0, len(text)
    while i < n - 1:
        if text[i:i + 2] == "{{":
            depth = 0
            j = i
            while j < n - 1:
                two = text[j:j + 2]
                if two == "{{":
                    depth += 1
                    j += 2
                elif two == "}}":
                    depth -= 1
                    j += 2
                    if depth == 0:
                        out.append(text[i:j])
                        break
                else:
                    j += 1
            else:
                break
            i = j
        else:
            i += 1
    return out


def split_top(s, sep="|"):
    parts, depth, cur = [], 0, []
    i = 0
    while i < len(s):
        two = s[i:i + 2]
        if two in ("{{", "[["):
            depth += 1
            cur.append(two)
            i += 2
        elif two in ("}}", "]]"):
            depth = max(0, depth - 1)
            cur.append(two)
            i += 2
        elif s[i] == sep and depth == 0:
            parts.append("".join(cur))
            cur = []
            i += 1
        else:
            cur.append(s[i])
            i += 1
    parts.append("".join(cur))
    return parts


def parse_template(block, title):
    """把 {{xxx图鉴|k=v|...}} 解析成 dict(值仍为原始 wikitext)。"""
    inner = block[2:-2]
    parts = split_top(inner)
    params = {}
    for part in parts[1:]:
        if "=" in part:
            k, v = part.split("=", 1)
            k = k.strip()
            if re.match(r"^[\w\u4e00-\u9fff/]+$", k):
                params[k] = v.strip().replace("{{PAGENAME}}", title)
    return params


def find_infobox(text, name):
    tagged = []
    for block in top_templates(text):
        head = block[2:].split("|", 1)[0].split("}}", 1)[0]
        head = re.sub(r"<!--.*?-->", "", head, flags=re.S).strip()
        if head == name:
            tagged.append(block)
    return tagged


INNER_TPL = re.compile(r"\{\{([^{}]*)\}\}")


def _one_inner_template(m):
    body = m.group(1)
    parts = [p.strip() for p in body.split("|")]
    name = parts[0]
    args = parts[1:]
    if name.startswith("颜色") or name.startswith("Color"):
        return args[-1] if args else ""
    if name.startswith("黑幕"):
        return " ".join(args)
    if name.startswith("图标"):
        return args[-1] if args else ""
    if name.startswith("施工中") or name.startswith("提示") or name.startswith("说明框"):
        return ""
    if name.startswith("#info") or name.startswith("#vardefine") or name.startswith("#ask") or name.startswith("#time"):
        return ""
    if name.startswith("注音"):
        return args[0] if args else ""
    if name.startswith("卡池") or name.startswith("光锥") and len(args) == 0:
        return ""
    return args[-1] if args else ""


def clean(text, keep_newlines=True):
    if not text:
        return ""
    s = text
    s = re.sub(r"<ref[^>]*/>", "", s)
    s = re.sub(r"<ref[^>]*>.*?</ref>", "", s, flags=re.S)
    for _ in range(8):
        new = INNER_TPL.sub(_one_inner_template, s)
        if new == s:
            break
        s = new
    s = re.sub(r"<!--.*?-->", "", s, flags=re.S)
    # 链接
    s = re.sub(r"\[\[(?:文件|File|Image|分类|Category):[^\]]*\]\]", "", s, flags=re.I)
    s = re.sub(r"\[\[[^\]|]*\|([^\]]*)\]\]", r"\1", s)
    s = re.sub(r"\[\[([^\]]*)\]\]", r"\1", s)
    # 外链 [url label] / [url]
    s = re.sub(r"\[https?://[^\s\]]+\s+([^\]]*)\]", r"\1", s)
    s = re.sub(r"\[https?://[^\]]*\]", "", s)
    # html
    s = re.sub(r"<\s*br\s*/?\s*>", "\n", s, flags=re.I)
    s = re.sub(r"</?\s*(?:p|div|span|center|small|big|font|b|strong|i|u|s|poem|ruby|rt|rp)\b[^>]*>", "", s, flags=re.I)
    s = re.sub(r"<[^>]+>", "", s)
    s = re.sub(r"'{2,}", "", s)
    s = s.replace("&nbsp;", " ")
    s = html.unescape(s)
    lines = [re.sub(r"[ \t]+", " ", ln).strip() for ln in s.splitlines()]
    if keep_newlines:
        out, blank = [], 0
        for ln in lines:
            if not ln:
                blank += 1
                if blank <= 1:
                    out.append("")
            else:
                blank = 0
                out.append(ln)
        return "\n".join(out).strip()
    return re.sub(r"\s+", " ", " ".join(lines)).strip()


def amount(v):
    m = re.search(r"(\d+)", v or "")
    return int(m.group(1)) if m else 0


def rarity(v):
    m = re.search(r"(\d)", v or "")
    return int(m.group(1)) if m else 0


def initials(text):
    out = []
    for ch in text or "":
        if "\u4e00" <= ch <= "\u9fff":
            py = lazy_pinyin(ch, style=Style.FIRST_LETTER)
            out.append(py[0].lower() if py else "")
        elif ch.isalnum():
            out.append(ch.lower())
    return "".join(out)


def full_pinyin(text):
    """无声调全拼：卡夫卡 -> kafuka（ü 归一为 v；非中英文符号跳过，如 阮•梅 -> ruanmei）。"""
    out = []
    for ch in text or "":
        if "\u4e00" <= ch <= "\u9fff":
            py = lazy_pinyin(ch, style=Style.NORMAL)
            if py:
                out.append(py[0].lower().replace("ü", "v").replace("u:", "v"))
        elif ch.isalnum():
            out.append(ch.lower())
    return "".join(out)


def source_url(title):
    return "https://wiki.biligame.com/sr/" + requests.utils.quote(title.replace(" ", "_"))


# ---------------- 4. 解析各类页面 ----------------

def parse_characters(pages, titles):
    rows = []
    for t in titles:
        text = pages.get(t)
        if not text:
            continue
        blocks = find_infobox(text, "角色图鉴")
        if not blocks:
            continue
        p = parse_template(blocks[0], t)
        name = clean(p.get("名称", t), False) or t
        rows.append({
            "id": t, "name": name,
            "rarity": rarity(p.get("稀有度")),
            "element": clean(p.get("元素属性", ""), False),
            "path": clean(p.get("命途", ""), False),
            "role": clean(p.get("角色定位", ""), False),
            "faction": clean(p.get("阵营", ""), False),
            "limited": 1 if clean(p.get("限定", ""), False) == "是" else 0,
            "tags": clean(p.get("TAG", ""), False),
            "soul_tags": clean(p.get("星魂TAG", ""), False),
            "title_text": clean(p.get("称号", ""), False),
            "notes": clean(p.get("角色详细", ""), True) or clean(p.get("介绍", ""), True),
            "cv": clean(p.get("中文CV", ""), False),
            "version": clean(p.get("实装版本", ""), False),
            "source_url": source_url(t),
            "icon": "",
        })
    return rows


def parse_equipment(pages, titles):
    rows = []
    for t in titles:
        text = pages.get(t)
        if not text:
            continue
        blocks = find_infobox(text, "光锥图鉴")
        if not blocks:
            continue
        p = parse_template(blocks[0], t)
        name = clean(p.get("名称", t), False) or t
        rows.append({
            "id": t, "name": name,
            "kind": "光锥",
            "rarity": rarity(p.get("稀有度")),
            "path": clean(p.get("命途", ""), False),
            "skill_name": clean(p.get("技能名称", ""), False),
            "skill_effect": clean(p.get("技能效果", ""), True),
            "hp": amount(p.get("80生命值", "")) or amount(p.get("生命值", "")),
            "atk": amount(p.get("80攻击力", "")) or amount(p.get("攻击力", "")),
            "def": amount(p.get("80防御力", "")) or amount(p.get("防御力", "")),
            "tags": clean(p.get("光锥TAG", ""), False),
            "notes": clean(p.get("光锥故事", ""), True),
            "version": clean(p.get("实装版本", ""), False),
            "obtain": clean(p.get("获取方式", "") or p.get("获取途径", ""), False),
            "source_url": source_url(t),
            "icon": "",
        })
    return rows


def parse_sets(pages, tunnel_titles, planet_titles):
    rows = []
    for titles, default_cat in ((tunnel_titles, "隧洞遗器"), (planet_titles, "位面饰品")):
        for t in titles:
            text = pages.get(t)
            if not text:
                continue
            blocks = find_infobox(text, "遗器套装")
            if not blocks:
                continue
            p = parse_template(blocks[0], t)
            name = clean(p.get("名称", t), False) or t
            cat = clean(p.get("类别", ""), False) or default_cat
            slots = ["头部", "手部", "躯干", "脚部"] if cat == "隧洞遗器" else ["位面球", "连结绳"]
            pieces = []
            for slot in slots:
                pname = clean(p.get(f"{slot}", ""), False)
                pdesc = clean(p.get(f"{slot}描述", ""), True)
                if pname or pdesc:
                    pieces.append({"slot": slot, "name": pname, "desc": pdesc})
            rows.append({
                "id": t, "name": name,
                "category": cat,
                "two_piece": clean(p.get("两件套效果", ""), True),
                "four_piece": clean(p.get("四件套效果", ""), True),
                "pieces_json": json.dumps(pieces, ensure_ascii=False),
                "tags": clean(p.get("TAG", ""), False),
                "version": clean(p.get("实装版本", ""), False),
                "obtain": clean(p.get("获取方式", "") or p.get("获取途径", ""), False),
                "source_url": source_url(t),
                "icon": "",
            })
    return rows


def parse_materials(pages, titles):
    rows = []
    for t in titles:
        text = pages.get(t)
        if not text:
            continue
        blocks = find_infobox(text, "材料图鉴")
        if not blocks:
            continue
        p = parse_template(blocks[0], t)
        name = clean(p.get("名称", t), False) or t
        rows.append({
            "id": t, "name": name,
            "mat_type": clean(p.get("类型", ""), False) or "其他",
            "rarity": rarity(p.get("稀有度")),
            "description": clean(p.get("描述", ""), True),
            "notes": clean(p.get("介绍", ""), True),
            "obtain": clean(p.get("获取方式", "") or p.get("获取途径", ""), True),
            "version": clean(p.get("实装版本", ""), False),
            "source_url": source_url(t),
            "icon": "",
        })
    return rows


def parse_guides(titles):
    rows = []
    for t in titles:
        name = t.split("/")[0].strip() or t
        rows.append({
            "id": t,
            "name": name,
            "title": name + " · 角色攻略",
            "category": "角色攻略",
            "source": "BWIKI",
            "url": source_url(t),
            "description": "BWIKI 角色攻略页（配装推荐、主副词条、配队思路），点击打开原页面查看。",
        })
    return rows


# ---------------- 4.5 角色配装推荐（光锥 / 遗器 / 词条） ----------------

LC_ICON_RE = re.compile(r"图标/(?:攻略\|)?光锥\|([^}|]+)")
RELIC_ICON_RE = re.compile(r"图标/(?:攻略\|)?遗器\|([^}]*)")
TEMPLATE_ARGS_RE = re.compile(r"\{\{图标/(?:攻略\|)?光锥\|[^}]*\}\}")


def _head(block):
    return block[2:].split("|", 1)[0].split("}}", 1)[0].strip()


def _section(text, heading):
    i = text.find(heading)
    if i < 0:
        return ""
    j = text.find("\n==", i + len(heading))
    return text[i + len(heading): j if j >= 0 else len(text)]


def _lc_name(val):
    m = LC_ICON_RE.search(val or "")
    return m.group(1).strip() if m else ""


def _relic_info(val):
    m = RELIC_ICON_RE.search(val or "")
    if not m:
        return "", ""
    args = [x.strip() for x in m.group(1).split("|") if x.strip()]
    if not args:
        return "", ""
    count = next((a for a in args if a.endswith("件套")), "")
    return args[0], count


def _template_action(block):
    inner = block[2:-2]
    parts = [p.strip() for p in split_top(inner)[1:]]
    return parts


def _parse_simple(build, block, char_id):
    p = parse_template(block, char_id)
    for key, dkey in (("毕业光锥", "毕业光锥描述"), ("毕业光锥2", "毕业光锥描述2"), ("毕业光锥3", "毕业光锥描述3")):
        nm = _lc_name(p.get(key, ""))
        if nm:
            build["grad"].append((nm, clean(p.get(dkey, ""), False)))
    for i in (1, 2, 3):
        nm = _lc_name(p.get(f"可选光锥{i}", ""))
        if nm:
            build["opt"].append((nm, clean(p.get(f"可选光锥描述{i}", ""), False)))
    for i in (1, 2, 3):
        for label, k, dk in (("隧洞遗器", f"隧洞遗器{i}", f"隧洞遗器描述{i}"),
                             ("位面饰品", f"位面饰品{i}", f"位面饰品描述{i}")):
            nm, cnt = _relic_info(p.get(k, ""))
            if nm:
                build["relics"].append({"type": label, "name": nm, "count": cnt,
                                        "desc": clean(p.get(dk, ""), False)})
    st = {}
    for k in ("躯干", "脚部", "位面球", "连结绳", "副词条"):
        v = clean(p.get(k, ""), False)
        if v:
            st[k] = v
    if st:
        build["stats"] = st


def _parse_detail(build, block):
    parts = split_top(block[2:-2])[1:]
    pending = None
    for part in parts:
        names = [x.strip() for x in LC_ICON_RE.findall(part) if x.strip()]
        residue = TEMPLATE_ARGS_RE.sub("", part).strip()
        if names and not residue:
            pending = names
        elif pending is not None and part.strip():
            reason = clean(part, True)
            if reason:
                build["detail"].append({"names": pending, "reason": reason})
            pending = None


def parse_guide_builds(pages, guide_titles, char_ids):
    """从角色攻略页的「配装推荐」提取每个流派的推荐光锥/遗器/词条。"""
    out = []
    for gt in guide_titles:
        char_id = gt.split("/")[0].strip()
        if char_id not in char_ids:
            continue
        text = strip_comments(pages.get(gt) or "")
        simple = _section(text, "===简易推荐===")
        detail = _section(text, "====光锥====")
        builds = []

        def start_build(name):
            for b in builds:
                if b["build_name"] == name:
                    return b
            b = {"build_name": name, "grad": [], "opt": [], "relics": [], "stats": {}, "detail": []}
            builds.append(b)
            return b

        declared = []
        blk_i = 0
        for block in top_templates(simple):
            head = _head(block)
            if head == "角色/配装推荐":
                args = _template_action(block)
                act = args[0] if args else ""
                if act in ("默认显示", "默认折叠") and len(args) > 1:
                    declared.append(clean(args[1], False) or "通用")
            elif head == "角色/配装推荐/简表":
                name = declared[blk_i] if blk_i < len(declared) else (declared[-1] if declared else "通用")
                blk_i += 1
                _parse_simple(start_build(name), block, char_id)

        declared_d = []
        d_i = 0
        for block in top_templates(detail):
            head = _head(block)
            if head == "角色/配装推荐":
                args = _template_action(block)
                act = args[0] if args else ""
                if act in ("默认显示", "默认折叠") and len(args) > 1:
                    declared_d.append(clean(args[1], False) or "通用")
            elif head == "角色/配装推荐/详表":
                name = declared_d[d_i] if d_i < len(declared_d) else (declared_d[-1] if declared_d else None)
                d_i += 1
                target = next((b for b in builds if b["build_name"] == name), None)
                if target is None:
                    target = next((b for b in builds if not b["detail"]), None)
                if target is None and builds:
                    target = builds[0]
                if target is not None:
                    _parse_detail(target, block)

        for idx, b in enumerate(builds):
            grad_names = [n for n, _ in b["grad"]]
            opt_names = [n for n, _ in b["opt"]]
            short_map = dict(b["grad"] + b["opt"])
            lcs, seen = [], set()
            for g in b["detail"]:
                names = g["names"]
                if any(n in grad_names for n in names):
                    tag = "毕业"
                elif any(n in opt_names for n in names):
                    tag = "可选"
                else:
                    tag = "备选"
                short = next((short_map[n] for n in names if short_map.get(n)), "")
                lcs.append({"names": names, "tag": tag, "short": short, "reason": g["reason"]})
                seen.update(names)
            for n, desc in b["grad"] + b["opt"]:
                if n not in seen:
                    lcs.append({"names": [n], "tag": "毕业" if n in grad_names else "可选",
                                "short": desc, "reason": ""})
                    seen.add(n)
            if not lcs:
                continue
            out.append({
                "id": f"{char_id}/{b['build_name']}",
                "character_id": char_id,
                "build_name": b["build_name"] or "通用",
                "sort": idx,
                "lightcones_json": json.dumps(lcs, ensure_ascii=False),
                "relics_json": json.dumps(b["relics"], ensure_ascii=False),
                "stats_json": json.dumps(b["stats"], ensure_ascii=False),
                "source_url": source_url(gt),
            })
            log("  build %s [%s]: 光锥 %d (%s) 遗器 %d" % (
                char_id, b["build_name"], len(lcs),
                "/".join(f"{x['tag']}:{'、'.join(x['names'])}" for x in lcs[:4]),
                len(b["relics"])))
    return out


# ---------------- 4.6 米游社开拓者笔记：全角色光锥/遗器推荐 ----------------

MYS_ALIASES = {
    "三月七": "三月七•存护",
    "仙舟三月七": "三月七•巡猎",
}


def _norm_title(t):
    return re.sub(r"[·•・\s]", "•", t or "").strip()


def _mys_cid(title, char_ids, norm_ids):
    if title in char_ids:
        return title
    return MYS_ALIASES.get(title) or norm_ids.get(_norm_title(title))


def parse_loadouts(char_ids, equipment_names):
    """读取米游社角色页：光锥/遗器推荐、星魂、头像、光锥图标，并同步图标资源。

    返回 (loadouts, eidolons, char_icons, equip_icons)。
    """
    import mys_wiki
    cache = mys_wiki.load_cache()
    if not cache.get("pages"):
        cache = mys_wiki.fetch_pages()
    raw = mys_wiki.load_all_loadouts()
    norm_ids = {_norm_title(x): x for x in char_ids}
    eq_set = set(equipment_names)
    eq_norm = {_norm_title(n): n for n in equipment_names}

    # --- 收集图标 URL ---
    char_url = {}
    for e in cache.get("entries") or []:
        cid = _mys_cid(e.get("title") or "", char_ids, norm_ids)
        if cid and e.get("icon"):
            char_url.setdefault(cid, e["icon"])
    lc_url = {}
    for e in cache.get("lc_entries") or []:
        t = e.get("title") or ""
        nm = t if t in eq_set else eq_norm.get(_norm_title(t))
        if nm and e.get("icon"):
            lc_url[nm] = e["icon"]

    lo_by_cid = {}
    for title, lo in raw.items():
        cid = _mys_cid(title, char_ids, norm_ids)
        if not cid or cid in lo_by_cid:
            continue
        lo_by_cid[cid] = lo
        if lo.get("icon"):
            char_url[cid] = lo["icon"]
        for l in lo.get("lightcones") or []:
            nm = l["name"] if l["name"] in eq_set else eq_norm.get(_norm_title(l["name"]))
            if nm and l.get("icon"):
                lc_url.setdefault(nm, l["icon"])

    # --- 同步图标到 assets（已存在的跳过） ---
    jobs = []
    char_icons = {}
    for cid, url in char_url.items():
        p = mys_wiki.icon_asset("ch", cid)
        char_icons[cid] = p
        jobs.append((p, url, 128))
    equip_icons = {}
    for nm, url in lc_url.items():
        p = mys_wiki.icon_asset("lc", nm)
        equip_icons[nm] = p
        jobs.append((p, url, 180))
    eid_icons = {}
    for cid, lo in lo_by_cid.items():
        for e in lo.get("eidolons") or []:
            if e.get("icon"):
                key = "%s#%d" % (cid, e["idx"])
                p = mys_wiki.icon_asset("sl", key)
                eid_icons[key] = p
                jobs.append((p, e["icon"], 128))
    mys_wiki.sync_icons(jobs, log=log)

    # --- 组装数据行 ---
    loadouts, eidolons = [], []
    for cid, lo in lo_by_cid.items():
        lcs = []
        for x in lo.get("lightcones") or []:
            nm = x["name"] if x["name"] in eq_set else eq_norm.get(_norm_title(x["name"]), x["name"])
            lcs.append({
                "name": x["name"], "rating": x["rating"], "stats": x["stats"],
                "wikiId": x["wikiId"], "icon": equip_icons.get(nm, ""),
            })
        if lcs or (lo.get("relics") or []):
            content_id = lo.get("contentId")
            loadouts.append({
                "character_id": cid,
                "source": "米游社·开拓者笔记",
                "source_url": "https://bbs.mihoyo.com/sr/wiki/content/%s/detail" % content_id if content_id else "",
                "lightcones_json": json.dumps(lcs, ensure_ascii=False),
                "relics_json": json.dumps(lo.get("relics") or [], ensure_ascii=False),
                "teams_json": json.dumps(lo.get("teams") or [], ensure_ascii=False),
            })
        for e in lo.get("eidolons") or []:
            eidolons.append({
                "character_id": cid, "idx": e["idx"], "name": e["name"],
                "description": e["description"],
                "icon": eid_icons.get("%s#%d" % (cid, e["idx"]), ""),
            })
    log("  米游社 loadouts=%d eidolons=%d char_icons=%d equip_icons=%d" % (
        len(loadouts), len(eidolons), len(char_icons), len(equip_icons)))
    return loadouts, eidolons, char_icons, equip_icons


def parse_char_stats(char_ids):
    """从米游社缓存读取角色基础属性（晋阶模块），映射到 BWIKI 角色 id。"""
    import mys_wiki
    cache = mys_wiki.load_cache()
    pages = cache.get("pages") or {}
    norm_ids = {_norm_title(x): x for x in char_ids}
    stats = {}
    for p in pages.values():
        cid = _mys_cid(p.get("title") or "", char_ids, norm_ids)
        if not cid or cid in stats:
            continue
        st = mys_wiki.parse_base_stats(p.get("ascension") or [])
        if st:
            stats[cid] = st
    log("  米游社 base stats: %d chars" % len(stats))
    return stats


def parse_taxonomy_icons(set_names, material_names):
    """遗器/材料图标：米游社遗器频道 + 材料/道具相关频道。"""
    import mys_wiki
    cache = mys_wiki.load_cache()
    if "set_entries" not in cache or "mat_entries" not in cache:
        cache = mys_wiki.fetch_taxonomy_entries(cache)
    jobs, set_icons, mat_icons = [], {}, {}
    for e in cache.get("set_entries") or []:
        t = e.get("title") or ""
        if t in set_names and e.get("icon"):
            p = mys_wiki.icon_asset("set", t)
            set_icons[t] = p
            jobs.append((p, e["icon"], 128))
    for e in cache.get("mat_entries") or []:
        t = e.get("title") or ""
        if t in material_names and t not in mat_icons and e.get("icon"):
            p = mys_wiki.icon_asset("mat", t)
            mat_icons[t] = p
            jobs.append((p, e["icon"], 96))
    mys_wiki.sync_icons(jobs, log=log)
    log("  taxonomy icons: sets=%d/%d mats=%d/%d" % (len(set_icons), len(set_names), len(mat_icons), len(material_names)))
    return set_icons, mat_icons


# ---------------- 5. 写 SQLite ----------------

SCHEMA_SQL = """
CREATE TABLE meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
CREATE TABLE characters (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, rarity INTEGER DEFAULT 0,
    element TEXT DEFAULT '', path TEXT DEFAULT '', role TEXT DEFAULT '',
    faction TEXT DEFAULT '', limited INTEGER DEFAULT 0, tags TEXT DEFAULT '',
    soul_tags TEXT DEFAULT '', title_text TEXT DEFAULT '', notes TEXT DEFAULT '',
    cv TEXT DEFAULT '', version TEXT DEFAULT '', source_url TEXT DEFAULT '',
    icon TEXT DEFAULT '',
    base_hp INTEGER DEFAULT 0, base_atk INTEGER DEFAULT 0, base_def INTEGER DEFAULT 0,
    base_spd INTEGER DEFAULT 0, energy INTEGER DEFAULT 0, trace_bonus TEXT DEFAULT '',
    growth_json TEXT DEFAULT '[]'
);
CREATE TABLE equipment (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, kind TEXT DEFAULT '', rarity INTEGER DEFAULT 0,
    path TEXT DEFAULT '', skill_name TEXT DEFAULT '', skill_effect TEXT DEFAULT '',
    hp INTEGER DEFAULT 0, atk INTEGER DEFAULT 0, def INTEGER DEFAULT 0,
    tags TEXT DEFAULT '', notes TEXT DEFAULT '', version TEXT DEFAULT '',
    obtain TEXT DEFAULT '', source_url TEXT DEFAULT '', icon TEXT DEFAULT ''
);
CREATE TABLE character_eidolons (
    character_id TEXT NOT NULL, idx INTEGER NOT NULL, name TEXT DEFAULT '',
    description TEXT DEFAULT '', icon TEXT DEFAULT '',
    PRIMARY KEY (character_id, idx)
);
CREATE TABLE sets (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT DEFAULT '',
    two_piece TEXT DEFAULT '', four_piece TEXT DEFAULT '', pieces_json TEXT DEFAULT '[]',
    tags TEXT DEFAULT '', version TEXT DEFAULT '', obtain TEXT DEFAULT '', source_url TEXT DEFAULT '',
    icon TEXT DEFAULT ''
);
CREATE TABLE materials (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, mat_type TEXT DEFAULT '', rarity INTEGER DEFAULT 0,
    description TEXT DEFAULT '', notes TEXT DEFAULT '', obtain TEXT DEFAULT '',
    version TEXT DEFAULT '', source_url TEXT DEFAULT '', icon TEXT DEFAULT ''
);
CREATE TABLE guides (
    id TEXT PRIMARY KEY, name TEXT DEFAULT '', title TEXT NOT NULL, category TEXT DEFAULT '',
    source TEXT DEFAULT '', url TEXT DEFAULT '', description TEXT DEFAULT ''
);
CREATE TABLE character_builds (
    id TEXT PRIMARY KEY, character_id TEXT NOT NULL, build_name TEXT NOT NULL,
    sort INTEGER DEFAULT 0, lightcones_json TEXT DEFAULT '[]',
    relics_json TEXT DEFAULT '[]', stats_json TEXT DEFAULT '{}',
    source_url TEXT DEFAULT ''
);
CREATE INDEX idx_builds_char ON character_builds(character_id);
CREATE TABLE character_loadouts (
    character_id TEXT PRIMARY KEY, source TEXT DEFAULT '', source_url TEXT DEFAULT '',
    lightcones_json TEXT DEFAULT '[]', relics_json TEXT DEFAULT '[]', teams_json TEXT DEFAULT '[]'
);
CREATE TABLE search_index (
    idx INTEGER PRIMARY KEY AUTOINCREMENT, game_id TEXT NOT NULL, entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL, name TEXT NOT NULL, pinyin TEXT DEFAULT '',
    pinyin_full TEXT DEFAULT '', extra TEXT DEFAULT ''
);
CREATE INDEX idx_search_name ON search_index(game_id, name);
CREATE INDEX idx_search_pinyin ON search_index(game_id, pinyin);
CREATE INDEX idx_search_pyfull ON search_index(game_id, pinyin_full);
CREATE INDEX idx_search_type ON search_index(game_id, entity_type);
"""


def insert(conn, table, row, cols):
    conn.execute("INSERT OR REPLACE INTO %s (%s) VALUES (%s)" % (table, ",".join(cols), ",".join("?" * len(cols))),
                 [row.get(c) for c in cols])


def build_db(chars, equipment, sets, materials, guides, builds, loadouts, eidolons, built_at):
    os.makedirs(os.path.dirname(OUT_DB), exist_ok=True)
    if os.path.exists(OUT_DB):
        os.remove(OUT_DB)
    conn = sqlite3.connect(OUT_DB)
    conn.executescript(SCHEMA_SQL)
    char_cols = ["id", "name", "rarity", "element", "path", "role", "faction", "limited", "tags",
                 "soul_tags", "title_text", "notes", "cv", "version", "source_url", "icon",
                 "base_hp", "base_atk", "base_def", "base_spd", "energy", "trace_bonus", "growth_json"]
    eq_cols = ["id", "name", "kind", "rarity", "path", "skill_name", "skill_effect", "hp", "atk", "def",
               "tags", "notes", "version", "obtain", "source_url", "icon"]
    set_cols = ["id", "name", "category", "two_piece", "four_piece", "pieces_json", "tags", "version", "obtain", "source_url", "icon"]
    mat_cols = ["id", "name", "mat_type", "rarity", "description", "notes", "obtain", "version", "source_url", "icon"]
    guide_cols = ["id", "name", "title", "category", "source", "url", "description"]
    for r in chars:
        insert(conn, "characters", r, char_cols)
    for r in equipment:
        insert(conn, "equipment", r, eq_cols)
    for r in sets:
        insert(conn, "sets", r, set_cols)
    for r in materials:
        insert(conn, "materials", r, mat_cols)
    for r in guides:
        insert(conn, "guides", r, guide_cols)
    build_cols = ["id", "character_id", "build_name", "sort", "lightcones_json", "relics_json", "stats_json", "source_url"]
    for r in builds:
        insert(conn, "character_builds", r, build_cols)
    lo_cols = ["character_id", "source", "source_url", "lightcones_json", "relics_json", "teams_json"]
    for r in loadouts:
        insert(conn, "character_loadouts", r, lo_cols)
    eid_cols = ["character_id", "idx", "name", "description", "icon"]
    for r in eidolons:
        insert(conn, "character_eidolons", r, eid_cols)

    idx_cols = ["game_id", "entity_type", "entity_id", "name", "pinyin", "pinyin_full", "extra"]
    def add_index(kind, rows, extra_fn):
        for r in rows:
            insert(conn, "search_index", {
                "game_id": GAME_ID, "entity_type": kind, "entity_id": r["id"],
                "name": r["name"], "pinyin": initials(r["name"]),
                "pinyin_full": full_pinyin(r["name"]), "extra": extra_fn(r),
            }, idx_cols)
    add_index("character", chars, lambda r: r["path"] + " " + r["element"])
    add_index("equipment", equipment, lambda r: r["path"])
    add_index("set", sets, lambda r: r["category"])
    add_index("material", materials, lambda r: r["mat_type"])
    add_index("guide", guides, lambda r: r["category"])

    meta = {
        "game_id": GAME_ID, "game_name": GAME_NAME, "short_name": SHORT_NAME,
        "pack_version": PACK_VERSION, "schema_version": str(SCHEMA_VERSION),
        "built_at": built_at, "source": SOURCE, "source_url": SOURCE_URL,
        "package_names": PACKAGE_NAMES,
        "equip_label": "光锥", "set_label": "遗器", "unit_label": "角色",
        "data_note": "数据整理自 B 站「崩坏：星穹铁道WIKI」（BWIKI，%s），仅保存结构化文本用于离线速查；原文、图片与攻略版权归原作者及 BWIKI 所有。点击条目可打开原页面。本工具不提供自动操作，不读取游戏数据。" % SOURCE_URL,
        "count_characters": str(len(chars)), "count_equipment": str(len(equipment)),
        "count_sets": str(len(sets)), "count_materials": str(len(materials)),
        "count_guides": str(len(guides)),
        "count_builds": str(len(builds)),
        "count_build_chars": str(len({b["character_id"] for b in builds})),
        "count_loadouts": str(len(loadouts)),
        "count_eidolons": str(len(eidolons)),
    }
    for k, v in meta.items():
        conn.execute("INSERT OR REPLACE INTO meta (key,value) VALUES (?,?)", (k, v))
    conn.execute("PRAGMA user_version = %d" % SCHEMA_VERSION)
    conn.commit()
    conn.execute("VACUUM")
    conn.close()


def main():
    warm()
    with open(os.path.join(ROOT, "pipeline", "categories.json"), "r", encoding="utf-8") as f:
        cats = json.load(f)
    members = {}
    for key, cat in CATEGORIES.items():
        members[key] = category_members(cat)
        log("category %s (%s): %d" % (key, cat, len(members[key])))
    titles = sorted({t for v in members.values() for t in v})
    log("unique titles:", len(titles))
    pages = fetch_all(titles)

    chars = parse_characters(pages, members["characters"])
    equipment = parse_equipment(pages, members["equipment"])
    sets = parse_sets(pages, members["sets_tunnel"], members["sets_planet"])
    materials = parse_materials(pages, members["materials"])
    guides = parse_guides(members["guides"])
    builds = parse_guide_builds(pages, members["guides"], {c["id"] for c in chars})
    loadouts, eidolons, char_icons, equip_icons = parse_loadouts(
        {c["id"] for c in chars}, [e["name"] for e in equipment])
    char_stats = parse_char_stats({c["id"] for c in chars})
    for c in chars:
        c["icon"] = char_icons.get(c["id"], "")
        st = char_stats.get(c["id"]) or {}
        c["base_hp"] = st.get("hp", 0)
        c["base_atk"] = st.get("atk", 0)
        c["base_def"] = st.get("def", 0)
        c["base_spd"] = st.get("spd", 0)
        c["energy"] = st.get("energy", 0)
        c["trace_bonus"] = st.get("traceBonus", "")
        bps = st.get("breakpoints") or []
        if st.get("base1"):
            bps = [{"level": 1, "pre": {}, "post": st["base1"]}] + bps
        c["growth_json"] = json.dumps(bps, ensure_ascii=False)
    for e in equipment:
        e["icon"] = equip_icons.get(e["name"], "")
    set_icons, mat_icons = parse_taxonomy_icons({s["name"] for s in sets}, {m["name"] for m in materials})
    for s in sets:
        s["icon"] = set_icons.get(s["name"], "")
    for m in materials:
        m["icon"] = mat_icons.get(m["name"], "")

    built_at = datetime.now(timezone(timedelta(hours=8))).strftime("%Y-%m-%d %H:%M +08:00")
    build_db(chars, equipment, sets, materials, guides, builds, loadouts, eidolons, built_at)

    # 质量统计
    empty_role = sum(1 for c in chars if not c["role"])
    empty_effect = sum(1 for e in equipment if not e["skill_effect"])
    no_two = sum(1 for s in sets if not s["two_piece"])
    log("--- parsed ---")
    log("characters=%d (empty role=%d) equipment=%d (empty effect=%d)" % (len(chars), empty_role, len(equipment), empty_effect))
    log("sets=%d (no 2pc=%d) materials=%d guides=%d builds=%d (chars=%d) loadouts=%d eidolons=%d" % (
        len(sets), no_two, len(materials), len(guides), len(builds), len({b["character_id"] for b in builds}),
        len(loadouts), len(eidolons)))
    log("db:", OUT_DB, "%.2f MB" % (os.path.getsize(OUT_DB) / 1048576.0))
    log("sha256:", hashlib.sha256(open(OUT_DB, "rb").read()).hexdigest()[:16])


if __name__ == "__main__":
    main()
