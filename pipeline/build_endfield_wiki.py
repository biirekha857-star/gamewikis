# -*- coding: utf-8 -*-
"""endfield 资源包构建 v2：sections 改为「块」结构（kv/text/rows/links），补全跨实体关联。"""
import os, sys, json, sqlite3, time, random, re
import requests

sys.stdout.reconfigure(encoding="utf-8")

ROOT = r"E:/gameshelper/_work/endfield"
OUTD = os.path.join(ROOT, "out")
ASSETS = os.path.join(ROOT, "pack_assets")
DB_PATH = os.path.join(ASSETS, "endfield.db")

GAME_ID = "endfield"
GAME_NAME = "明日方舟：终末地"
SCHEMA_VERSION = 101
PACK_VERSION = "1.2.0"
DATA_VERSION = "1.7"

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
S = requests.Session()
S.headers.update({"User-Agent": UA, "Accept": "image/avif,image/webp,image/png,*/*", "Referer": "https://www.fz.wiki/"})

from pypinyin import lazy_pinyin, Style
def initials(name):
    return "".join(p[0].lower() for p in lazy_pinyin(name, style=Style.NORMAL) if p)
def full_pinyin(name):
    return "".join(lazy_pinyin(name, style=Style.NORMAL)).lower()

merged = json.load(open(os.path.join(OUTD, "endfield_merged.json"), encoding="utf-8"))

def clean(v):
    if v is None:
        return ""
    if isinstance(v, bool):
        return ""
    if isinstance(v, (int, float)):
        return str(int(v)) if isinstance(v, float) and v == int(v) else str(v)
    return str(v).strip()

PLACEHOLDER = re.compile(r"\{([A-Za-z_][A-Za-z0-9_]*(?:[+-]\d+(?:\.\d+)?)?)(?::([^{}]*))?\}")
RTAG = re.compile(r"<[#@][^>]*>|</>")

def _fmt_value(v, fmt):
    try:
        f = float(v)
    except (TypeError, ValueError):
        return clean(v)
    if fmt and fmt.endswith("%"):
        dec = len(fmt[:-1].split(".")[1]) if "." in fmt[:-1] else 0
        return f"{f * 100:.{dec}f}%"
    if fmt and "." in fmt:
        dec = len(fmt.split(".")[1])
        return f"{f:.{dec}f}"
    return str(int(round(f))) if abs(f) < 1e12 else clean(v)

def clean_rich(t, values=None):
    """清理 fz 富文本：去掉 <@ba.key>…</> 富文本标签，占位符有 values 时填真值否则删除。"""
    t = clean(t)
    t = RTAG.sub("", t)
    def sub(m):
        name, fmt = m.group(1), m.group(2)
        vals = values if isinstance(values, dict) else {}
        if name in vals and vals[name] is not None:
            return _fmt_value(vals[name], fmt)
        if name.lower().startswith("1-") and name[2:] in vals:
            return _fmt_value(1 - float(vals[name[2:]]), fmt or "0%")
        m2 = re.match(r"^([A-Za-z_][A-Za-z0-9_]*)([+-])(\d+(?:\.\d+)?)$", name)
        if m2 and m2.group(1) in vals and vals[m2.group(1)] is not None:
            num = float(vals[m2.group(1)]) + (1 if m2.group(2) == "+" else -1) * float(m2.group(3))
            return _fmt_value(num, fmt)
        return ""
    t = PLACEHOLDER.sub(sub, t)
    t = re.sub(r"[ \t]+\n", "\n", t)
    return t.replace("：\n", "：").strip()

def plain_md(t):
    """yuanaruru markdown 文本转纯文本（保留段落换行，去引用符与链接）。"""
    t = clean(t)
    t = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", t)
    t = t.replace("**", "").replace("\\\n", "\n")
    t = re.sub(r"(?m)^\s*>\s?", "", t)
    t = re.sub(r"(?m)^\s*---+\s*$", "", t)
    t = re.sub(r"\n{3,}", "\n\n", t)
    return t.strip()

def md_table_to_rows(md):
    rows = []
    for line in clean(md).splitlines():
        line = line.strip()
        if not line.startswith("|") or re.match(r"^\|[\s:\-|]+\|$", line):
            continue
        cells = [plain_md(c).strip() for c in line.strip("|").split("|")]
        rows.append(cells)
    return rows

def fix_text(t):
    """清理 fz 文本里的 {poise:0} 之类占位符与富文本标签。"""
    return clean_rich(t)

def slug_of(name):
    return re.sub(r"[\s/]+", "_", name)

# ---------------- 图标 ----------------
icon_jobs = []
def want_icon(url, etype, slug):
    if not url or not str(url).startswith("http"):
        return ""
    rel = f"wiki_icons/endfield/{etype}/{slug}.png"
    icon_jobs.append((str(url), rel))
    return rel

def download_icons():
    ok = skip = fail = 0
    for url, rel in icon_jobs:
        dst = os.path.join(ASSETS, rel.replace("/", os.sep))
        if os.path.exists(dst) and os.path.getsize(dst) > 500:
            skip += 1
            continue
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        try:
            r = S.get(url, timeout=(6, 20))
            if r.status_code == 200 and len(r.content) > 300:
                open(dst, "wb").write(r.content)
                ok += 1
            else:
                fail += 1
        except Exception:
            fail += 1
        time.sleep(random.uniform(0.05, 0.15))
    print(f"icons: ok={ok} skip={skip} fail={fail}", flush=True)

# ---------------- 实体 id 映射（关联用） ----------------
op_ids = {name: slug_of(name) for name in merged["operators"]}
weapon_ids = {name: slug_of(name) for name in merged["weapons"]}
gear_ids = {name: slug_of(name) for name in merged["equipment"]}
item_ids = {}
for name in merged["items"]:
    disp = name.split("/")[-1] if "/" in name else name
    item_ids.setdefault(disp, slug_of(disp))

def link(type_, id_, name, sub=""):
    return {"type": type_, "id": id_, "name": name, "sub": sub}

# 武器 → 适配干员（由干员的 fitWeapons 反向索引）
weapon_fit_ops = {}
for name, o in merged["operators"].items():
    for grp in ("skillFit", "attrFit"):
        for w in ((o.get("fz") or {}).get("fitWeapons") or {}).get(grp, []):
            wname = w.get("name")
            if wname:
                weapon_fit_ops.setdefault(wname, {"skillFit": [], "attrFit": []})[grp].append(
                    link("operator", op_ids[name], name, "★" * (w.get("rarity") or 0)))

# 材料引用 → 物品条目（name → item id）
def item_link(name, qty=None, tier=None):
    disp = name.split("/")[-1] if "/" in name else name
    iid = item_ids.get(disp)
    if not iid:
        return None
    sub = " ×%s" % qty if qty else ""
    if tier:
        sub += " T%s" % tier
    return link("item", iid, disp, sub)

# 装备 → 同套组
suit_gear = {}
for name, g in merged["equipment"].items():
    sn = g.get("suitName")
    if sn:
        suit_gear.setdefault(sn, []).append(link("gear", gear_ids[name], name, g.get("slotType") or ""))

# ---------------- 块构造 ----------------
def blk(title):
    return {"title": title, "kv": [], "text": None, "rows": [], "links": []}

def kv(blocks, title, pairs):
    items = [(clean(k), clean(v)) for k, v in pairs if clean(v)]
    if not items:
        return
    b = blk(title)
    b["kv"] = items
    blocks.append(b)

def textb(blocks, title, text):
    t = fix_text(text)
    if t:
        blocks.append({"title": title, "text": t, "kv": [], "rows": [], "links": []})

def rowsb(blocks, title, rows, note=None):
    rr = [[clean(c) for c in r] for r in (rows or []) if any(clean(c) for c in r)]
    if not rr:
        return
    b = blk(title)
    b["rows"] = rr
    if note:
        b["text"] = note
    blocks.append(b)

def linksb(blocks, title, links, sub=""):
    ls = [l for l in links if l]
    if not ls:
        return
    blocks.append({"title": title, "text": sub, "kv": [], "rows": [], "links": ls})

def build_operator(name, o):
    fz, y = o.get("fz") or {}, o.get("yuan") or {}
    blocks = []
    rar = fz.get("rarity") or y.get("rarity") or 0
    kvp = [
        ("稀有度", "★" * int(rar) if rar else ""),
        ("职业", fz.get("profession") or y.get("profession") or ""),
        ("属性", fz.get("element") or y.get("element") or ""),
        ("武器类型", fz.get("weaponType") or ""),
        ("阵营", fz.get("faction") or y.get("faction") or ""),
    ]
    mk = fz.get("metaKV")
    if isinstance(mk, dict):
        kvp += [(k, v) for k, v in mk.items() if k != "代号"]
    elif isinstance(mk, list):
        kvp += [(r[0], r[1] if len(r) > 1 else "") for r in mk if isinstance(r, list) and r and clean(r[0]) != "代号"]
    cv = y.get("cv") or (fz.get("bio") or {}).get("cv") if isinstance(fz.get("bio"), dict) else None
    if isinstance(cv, dict):
        cv = " / ".join(f"{k.replace('配音', '')} {v}" for k, v in cv.items() if v)
    elif isinstance(cv, list):
        cv = "、".join(clean(x) for x in cv)
    kvp.append(("CV", cv))
    if y.get("aliases"):
        kvp.append(("别名", "、".join(y["aliases"]) if isinstance(y["aliases"], list) else clean(y["aliases"])))
    kv(blocks, "基本资料", kvp)

    # 基础数值：Lv1 / 满级 两列
    stat_rows = []
    sr = fz.get("statRows")
    if isinstance(sr, dict):
        for key, v in sr.items():
            if isinstance(v, dict):
                lab = v.get("label") or key
                lv1, lvmax = v.get("lv1"), v.get("lvMax")
                if lv1 is not None or lvmax is not None:
                    stat_rows.append([lab, clean(lv1) + " → " + clean(lvmax)])
    for t in (fz.get("statTalents") or []):
        if isinstance(t, dict) and t.get("name"):
            stat_rows.append([clean(t["name"]), fix_text(t.get("desc"))])
    rowsb(blocks, "基础数值", stat_rows)

    # 技能：描述 + 12 级参数表（窄表：参数 | Lv1→M3 一行）
    y_skills = y.get("skillsText") or {}
    for sk in (fz.get("skills") or []):
        title = clean(sk.get("name"))
        yd = y_skills.get(title)
        desc = plain_md(yd.get("text")) if isinstance(yd, dict) and yd.get("text") else clean_rich(sk.get("desc"))
        pt = sk.get("paramTable") or {}
        prows = []
        if isinstance(pt, dict) and pt.get("rows"):
            lv = pt.get("levelLabels") or []
            for r in pt["rows"]:
                if not isinstance(r, dict) or not r.get("label"):
                    continue
                vals = [clean(v) for v in (r.get("values") or [])]
                # 若所有等级值相同，只显示一个值，避免刷屏
                if len(set(vals)) == 1 and vals:
                    prows.append([clean(r["label"]), vals[0]])
                else:
                    prows.append([clean(r["label"]), " ".join(f"{lv[i] if i < len(lv) else i+1}:{v}" for i, v in enumerate(vals))])
        b = blk(f"技能 · {title}")
        if desc:
            b["text"] = desc
        if prows:
            b["rows"] = prows
        if b["text"] or b["rows"]:
            blocks.append(b)

    # 天赋：fz.talentsRaw 带 values，占位符填真值
    for t in (fz.get("talentsRaw") or []):
        if not isinstance(t, dict) or not t.get("name"):
            continue
        desc = clean_rich(t.get("desc"), t.get("values"))
        if not desc:
            continue
        stage = t.get("unlockStage") or t.get("level") or ""
        rowsb(blocks, f"天赋 · {t['name']}", [[f"精英化·{stage}" if stage else "效果", desc]])

    # 潜能
    pot_rows = []
    for p in (fz.get("potentialsRaw") or []):
        if isinstance(p, dict) and p.get("name"):
            pot_rows.append([clean(p.get("level") or p.get("idx") or len(pot_rows) + 1), clean(p.get("name")),
                             clean_rich(p.get("desc"), p.get("values"))])
    rowsb(blocks, "潜能", pot_rows)

    # 适配武器（关联 → 武器详情）
    fw = fz.get("fitWeapons") or {}
    skill_fit = [link("weapon", weapon_ids.get(w.get("name"), slug_of(w.get("name") or "")), w.get("name") or "",
                      "技能适配" + (" · ★%s" % w.get("rarity") if w.get("rarity") else ""))
                 for w in (fw.get("skillFit") or []) if w.get("name")]
    attr_fit = [link("weapon", weapon_ids.get(w.get("name"), slug_of(w.get("name") or "")), w.get("name") or "",
                     "属性适配" + (" · ★%s" % w.get("rarity") if w.get("rarity") else ""))
                for w in (fw.get("attrFit") or []) if w.get("name")]
    linksb(blocks, "推荐武器 · 技能适配", skill_fit)
    linksb(blocks, "推荐武器 · 属性适配", attr_fit)

    # 突破 / 技能升级材料 → 物品
    mat_links = []
    mats = fz.get("materials") or {}
    for key, title in (("ascension", "精英化材料"), ("skillUp", "技能升级材料")):
        for group in (mats.get(key) or []):
            if not isinstance(group, dict):
                continue
            for it in (group.get("items") or []):
                l = item_link(it.get("name") or "", qty=it.get("qty"), tier=it.get("tier"))
                if l:
                    l["sub"] = f"{title} · {l['sub']}".strip(" ·")
                    mat_links.append(l)
    if mat_links:
        # 去重保序
        seen = set(); uniq = []
        for l in mat_links:
            k = (l["type"], l["id"])
            if k not in seen:
                seen.add(k); uniq.append(l)
        linksb(blocks, "培养材料", uniq)

    logi_table = y.get("logisticsTable")
    if isinstance(logi_table, list) and len(logi_table) > 1:
        rowsb(blocks, "后勤技能", logi_table[1:])
    else:
        logi = y.get("logisticsText")
        if logi:
            textb(blocks, "后勤技能", plain_md(logi if isinstance(logi, str) else json.dumps(logi, ensure_ascii=False)))

    bio = fz.get("bio")
    bio_profile = bio.get("profile") if isinstance(bio, dict) else clean(bio)
    if bio_profile or y.get("quote"):
        textb(blocks, "档案简介", bio_profile or y.get("quote"))
    return blocks

def build_weapon(name, w):
    fz, y = w.get("fz") or {}, {k: v for k, v in w.items() if k != "fz"}
    blocks = []
    rar = fz.get("rarity") or y.get("rarity") or 0
    kvp = [("稀有度", "★" * int(rar) if rar else ""), ("类别", y.get("weaponClass") or fz.get("weaponClass") or ""),
           ("攻击曲线", y.get("atkCurve") or ""), ("副词条", y.get("subStats") or ""), ("推荐", y.get("recommended") or "")]
    kv(blocks, "基本资料", kvp)

    # 属性：曲线取首尾 + 副词条
    st = fz.get("stats")
    if isinstance(st, dict):
        curve = st.get("curve") or []
        if curve:
            rowsb(blocks, "攻击曲线", [["Lv%s" % c.get("lv"), clean(c.get("atk"))] for c in curve[:10]] +
                  ([["…", "（共 %d 级）" % len(curve)]] if len(curve) > 10 else []))

    for sk in (fz.get("skills") or []):
        nm = clean(sk.get("name"))
        ds = fix_text(sk.get("desc"))
        if nm:
            textb(blocks, f"技能 · {nm}", ds or "（无描述）")

    # 适配干员（反向索引）
    fo = weapon_fit_ops.get(name) or {}
    linksb(blocks, "适配干员 · 技能适配", fo.get("skillFit") or [])
    linksb(blocks, "适配干员 · 属性适配", fo.get("attrFit") or [])

    # 升级材料
    mat_links = []
    mats = fz.get("materials") or {}
    if isinstance(mats, dict):
        gold = mats.get("goldItem")
        if isinstance(gold, dict) and gold.get("name"):
            l = item_link(gold.get("name"), tier=gold.get("tier"))
            if l: mat_links.append(l)
        for mk in ("break", "upgrade", "items"):
            mv = mats.get(mk)
            if isinstance(mv, list):
                for it in mv:
                    if isinstance(it, dict):
                        l = item_link(it.get("name") or "", qty=it.get("qty"), tier=it.get("tier"))
                        if l: mat_links.append(l)
    if mat_links:
        seen = set(); uniq = []
        for l in mat_links:
            k = (l["type"], l["id"])
            if k not in seen:
                seen.add(k); uniq.append(l)
        linksb(blocks, "培养材料", uniq)

    if y.get("flavor") or fz.get("flavor"):
        textb(blocks, "武器描述", fz.get("flavor") or y.get("flavor"))
    return blocks

def build_gear(name, g):
    blocks = []
    kv(blocks, "基本资料", [
        ("稀有度", "★" * int(g.get("rarity") or 0) if g.get("rarity") else ""),
        ("部位", g.get("slotType") or ""), ("部件类型", g.get("partType") or ""),
        ("套组", g.get("suitName") or ""), ("等级", g.get("level") or ""), ("获取", g.get("source") or ""),
    ])
    # 属性：rows 里 label + value
    st = g.get("stats")
    if isinstance(st, dict) and st.get("rows"):
        rr = []
        for row in st["rows"]:
            if not isinstance(row, dict):
                continue
            lab = row.get("label") or ""
            val = row.get("value")
            if val is None:
                continue
            v = clean(val)
            if row.get("isPercent"):
                v = v + "%"
            rr.append([lab, v])
        rowsb(blocks, "属性", rr)
    if g.get("description"):
        textb(blocks, "效果说明", g.get("description"))
    if g.get("flavor"):
        textb(blocks, "描述", g.get("flavor"))
    # 同套组装备（关联）
    sn = g.get("suitName")
    if sn and sn in suit_gear:
        others = [l for l in suit_gear[sn] if l["id"] != gear_ids.get(name)]
        linksb(blocks, f"同套组 · {sn}", others)
    # 制造材料 → 物品
    items = []
    sg = g.get("suit") or {}
    for p in (sg.get("pieces") or []) if isinstance(sg, dict) else []:
        pass
    mats = g.get("materials")
    if isinstance(mats, list):
        for m in mats:
            if isinstance(m, dict):
                l = item_link(m.get("name") or "", qty=m.get("qty"), tier=m.get("tier"))
                if l: items.append(l)
    if items:
        linksb(blocks, "制造材料", items)
    return blocks

def build_enemy(name, e):
    blocks = []
    kv(blocks, "基本资料", [("类别", e.get("displayType") or ""), ("称号", e.get("title") or "")])
    if e.get("stats"):
        rowsb(blocks, "数值", e["stats"] if isinstance(e["stats"], list) else None)
    if e.get("combatStats"):
        rowsb(blocks, "战斗数值", e["combatStats"] if isinstance(e["combatStats"], list) else None)
    if e.get("resistances"):
        rowsb(blocks, "抗性", e["resistances"] if isinstance(e["resistances"], list) else None)
    for key, title in (("abilities", "能力"), ("drops", "掉落")):
        v = e.get(key)
        if v:
            if isinstance(v, list) and v and isinstance(v[0], list):
                rowsb(blocks, title, v)
            else:
                textb(blocks, title, json.dumps(v, ensure_ascii=False)[:900])
    if e.get("tips"):
        textb(blocks, "应对提示", json.dumps(e["tips"], ensure_ascii=False)[:700])
    return blocks

def build_item(name, it):
    blocks = []
    kv(blocks, "物品信息", [("分类", it.get("category") or "")])
    if it.get("body"):
        textb(blocks, "描述", it["body"])
    return blocks

def build_pool(name, p):
    blocks = []
    up = "、".join(f"{u.get('name')}({clean(u.get('rarity'))}★)" for u in (p.get("up") or []))
    kv(blocks, "卡池信息", [
        ("类型", p.get("typeLabel") or p.get("poolType") or ""), ("UP", up),
        ("单抽", p.get("costSingle") or ""), ("十连", p.get("costTen") or ""),
        ("时间", f"{p.get('open') or ''} ~ {p.get('close') or ''}"),
    ])
    # UP 角色关联
    ls = []
    for u in (p.get("up") or []):
        nm = u.get("name")
        if nm and nm in op_ids:
            ls.append(link("operator", op_ids[nm], nm, "UP 干员"))
    linksb(blocks, "UP 干员", ls)
    return blocks

def build_dungeon(name, d):
    blocks = []
    kv(blocks, "副本信息", [
        ("BOSS", d.get("bossName") or ""), ("类别", d.get("category") or ""), ("系列", d.get("seriesName") or ""),
        ("推荐等级", f"{d.get('minRecLv') or '?'} ~ {d.get('maxRecLv') or '?'}"),
    ])
    if d.get("intro"):
        textb(blocks, "简介", d["intro"])
    if d.get("stages"):
        rowsb(blocks, "关卡", [[s.get("title") or "", s.get("recommendedLevel") or "",
                               clean(s.get("description"))[:200]] for s in d["stages"]])
    return blocks

def build_doc(name, doc, group):
    blocks = []
    if doc.get("quote"):
        textb(blocks, "", doc["quote"])
    for t, s in (doc.get("sections") or {}).items():
        b = blk(t)
        if s.get("text"):
            b["text"] = fix_text(s["text"])
        if s.get("tables"):
            b["rows"] = [[clean(c) for c in r] for r in s["tables"] if any(clean(c) for c in r)]
        if b["text"] or b["rows"]:
            blocks.append(b)
    return blocks

# ---------------- 组装 entries ----------------
rows = []
built_names = set()

for name, o in merged["operators"].items():
    fz = o.get("fz") or {}
    y = o.get("yuan") or {}
    rar = fz.get("rarity") or y.get("rarity") or 0
    prof = fz.get("profession") or y.get("profession") or ""
    elem = fz.get("element") or y.get("element") or ""
    icon = want_icon(fz.get("icon"), "operator", slug_of(name))
    secs = build_operator(name, o)
    rows.append(("operator", slug_of(name), name, f"{prof} · {elem}".strip(" ·"), prof, int(rar or 0),
                 json.dumps({"element": elem, "faction": fz.get("faction") or y.get("faction") or ""}, ensure_ascii=False),
                 icon, clean(y.get("quote"))[:140], json.dumps(secs, ensure_ascii=False), "", 0))

for name, w in merged["weapons"].items():
    fz, y = w.get("fz") or {}, {k: v for k, v in w.items() if k != "fz"}
    rar = fz.get("rarity") or y.get("rarity") or 0
    wc = y.get("weaponClass") or ""
    icon = want_icon(fz.get("icon"), "weapon", slug_of(name))
    secs = build_weapon(name, w)
    rows.append(("weapon", slug_of(name), name, wc, wc, int(rar or 0), "", icon,
                 clean(y.get("flavor"))[:140], json.dumps(secs, ensure_ascii=False), "", 0))

for name, g in merged["equipment"].items():
    icon = want_icon(g.get("icon"), "gear", slug_of(name))
    secs = build_gear(name, g)
    rows.append(("gear", slug_of(name), name, f"{g.get('suitName') or ''} · {g.get('slotType') or ''}".strip(" ·"),
                 g.get("partType") or "", int(g.get("rarity") or 0), "", icon, clean(g.get("description"))[:140],
                 json.dumps(secs, ensure_ascii=False), "", 0))

for name, e in merged["enemies"].items():
    icon = want_icon(e.get("icon"), "enemy", slug_of(name))
    secs = build_enemy(name, e)
    rows.append(("enemy", slug_of(name), name, e.get("displayType") or "", e.get("displayType") or "",
                 0, "", icon, "", json.dumps(secs, ensure_ascii=False), "", 0))

for name, it in merged["items"].items():
    disp_name = name.split("/")[-1] if "/" in name else name
    if disp_name in built_names:
        continue
    built_names.add(disp_name)
    secs = build_item(disp_name, it)
    cat = (it.get("category") or "").split(" / ")[0]
    rows.append(("item", slug_of(disp_name), disp_name, it.get("category") or "", cat, 0, "", "",
                 clean(it.get("summary"))[:140], json.dumps(secs, ensure_ascii=False), "", 0))

for p in merged["gacha"]["pools"]:
    name = p.get("name") or p.get("poolId")
    secs = build_pool(name, p)
    rows.append(("pool", clean(p.get("poolId")) or slug_of(name), name, p.get("typeLabel") or "", p.get("typeLabel") or "",
                 0, "", "", (p.get("open") or "")[:60], json.dumps(secs, ensure_ascii=False), "", 0))

for name, d in merged["dungeons"].items():
    title = d.get("title") or name
    secs = build_dungeon(name, d)
    rows.append(("dungeon", slug_of(title), title.split("/")[-1] if "/" in title else title,
                 d.get("category") or "", d.get("category") or "", 0, "", "", clean(d.get("intro"))[:140],
                 json.dumps(secs, ensure_ascii=False), "", 0))

doc_groups = [("systems", "游戏系统", merged["systems"]), ("aic", "集成工业", merged["aic"]),
              ("missions", "任务", merged["missions"]), ("community", "社区与版本", merged["community"])]
for key, group, src in doc_groups:
    for slug, doc in src.items():
        secs = build_doc(slug, doc, group)
        title = doc.get("title") or slug
        rows.append(("doc", slug, title, group, group, 0, "", "", fix_text(doc.get("quote"))[:140],
                     json.dumps(secs, ensure_ascii=False), "", 0))

print("entries:", len(rows), {t: sum(1 for r in rows if r[0] == t) for t in set(r[0] for r in rows)}, flush=True)

# ---------------- 写 db ----------------
os.makedirs(ASSETS, exist_ok=True)
if os.path.exists(DB_PATH):
    os.remove(DB_PATH)
conn = sqlite3.connect(DB_PATH)
conn.executescript("""
CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE entries (
    id TEXT NOT NULL, type TEXT NOT NULL, name TEXT NOT NULL,
    subtitle TEXT DEFAULT '', category TEXT DEFAULT '', rarity INTEGER DEFAULT 0,
    tags TEXT DEFAULT '', icon TEXT DEFAULT '', summary TEXT DEFAULT '',
    content_json TEXT DEFAULT '[]', source_url TEXT DEFAULT '', sort INTEGER DEFAULT 0,
    PRIMARY KEY (type, id)
);
CREATE INDEX idx_entries_cat ON entries(type, category);
CREATE INDEX idx_entries_rar ON entries(type, rarity DESC);
CREATE TABLE search_index (
    idx INTEGER PRIMARY KEY AUTOINCREMENT, game_id TEXT NOT NULL, entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL, name TEXT NOT NULL, pinyin TEXT DEFAULT '',
    pinyin_full TEXT DEFAULT '', extra TEXT DEFAULT ''
);
CREATE INDEX idx_search_name ON search_index(game_id, name);
CREATE INDEX idx_search_pinyin ON search_index(game_id, pinyin);
CREATE INDEX idx_search_pyfull ON search_index(game_id, pinyin_full);
CREATE INDEX idx_search_type ON search_index(game_id, entity_type);
""")

counts = {}
for (etype, eid, name, subtitle, category, rarity, tags, icon, summary, cj, src_url, sort) in rows:
    conn.execute(
        "INSERT OR REPLACE INTO entries (id,type,name,subtitle,category,rarity,tags,icon,summary,content_json,source_url,sort)"
        " VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
        (eid, etype, name, subtitle, category, rarity, tags, icon, summary, cj, src_url, sort))
    conn.execute(
        "INSERT INTO search_index (game_id,entity_type,entity_id,name,pinyin,pinyin_full,extra) VALUES (?,?,?,?,?,?,?)",
        (GAME_ID, etype, eid, name, initials(name), full_pinyin(name), subtitle))
    counts[etype] = counts.get(etype, 0) + 1

labels = {"operator": "干员", "weapon": "武器", "gear": "装备", "enemy": "敌人",
          "item": "物品", "pool": "卡池", "dungeon": "副本", "doc": "百科"}
order = ["operator", "weapon", "gear", "enemy", "item", "pool", "dungeon", "doc"]
entry_types = [{"type": t, "label": labels[t], "count": counts.get(t, 0)} for t in order if counts.get(t)]

meta = {
    "game_id": GAME_ID, "game_name": GAME_NAME, "short_name": "终末地",
    "pack_version": PACK_VERSION, "schema_version": str(SCHEMA_VERSION),
    "built_at": time.strftime("%Y-%m-%d %H:%M:%S"),
    "source": "fz.wiki + yuanaruru", "source_url": "https://www.fz.wiki/",
    "package_names": "com.hypergryph.endfield,com.Hypergryph.Endfield",
    "equip_label": "装备", "set_label": "武器", "unit_label": "干员",
    "data_note": "数据整理自 fz.wiki 与 yuanaruru 终末地维基（游戏数据版本 %s），仅保存结构化文本与图标用于离线速查；原文、图片与攻略版权归原作者及原站所有。" % DATA_VERSION,
    "count_characters": str(counts.get("operator", 0)), "count_equipment": str(counts.get("gear", 0)),
    "count_sets": str(counts.get("weapon", 0)), "count_materials": str(counts.get("item", 0)),
    "count_guides": str(counts.get("doc", 0)), "count_builds": str(counts.get("dungeon", 0)),
    "count_build_chars": "0", "count_loadouts": str(counts.get("pool", 0)),
    "entry_types": json.dumps(entry_types, ensure_ascii=False), "data_version": DATA_VERSION,
}
for k, v in meta.items():
    conn.execute("INSERT OR REPLACE INTO meta (key,value) VALUES (?,?)", (k, v))
conn.execute("PRAGMA user_version = %d" % SCHEMA_VERSION)
conn.commit()
conn.execute("VACUUM")
conn.close()
print("db written:", DB_PATH, f"{os.path.getsize(DB_PATH)/1024/1024:.1f} MB", flush=True)

download_icons()
