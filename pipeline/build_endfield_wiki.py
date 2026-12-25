# -*- coding: utf-8 -*-
"""
endfield 资源包构建：out/endfield_merged.json → endfield.db（通用图鉴 schema 101）+ 图标资产。
schema 101 = meta + entries + search_index，与 App 端 WikiRepository 双 schema 支持配套。
"""
import os, sys, json, sqlite3, time, random, re, faulthandler
import requests

sys.stdout.reconfigure(encoding="utf-8")
faulthandler.dump_traceback_later(90, repeat=True, file=sys.stderr)

ROOT = r"E:/gameshelper/_work/endfield"
OUTD = os.path.join(ROOT, "out")
ASSETS = os.path.join(ROOT, "pack_assets")
DB_PATH = os.path.join(ASSETS, "endfield.db")

GAME_ID = "endfield"
GAME_NAME = "明日方舟：终末地"
SCHEMA_VERSION = 101
PACK_VERSION = "1.0.0"
DATA_VERSION = "1.7"

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
S = requests.Session()
S.headers.update({"User-Agent": UA, "Accept": "image/avif,image/webp,image/png,*/*", "Referer": "https://www.fz.wiki/"})

try:
    from pypinyin import lazy_pinyin, Style
    def initials(name):
        return "".join(p[0].lower() for p in lazy_pinyin(name, style=Style.NORMAL) if p)
    def full_pinyin(name):
        return "".join(lazy_pinyin(name, style=Style.NORMAL)).lower()
except Exception:
    def initials(name): return ""
    def full_pinyin(name): return ""

merged = json.load(open(os.path.join(OUTD, "endfield_merged.json"), encoding="utf-8"))

def clean(v):
    if v is None:
        return ""
    if isinstance(v, (int, float)):
        return str(int(v)) if isinstance(v, float) and v == int(v) else str(v)
    return str(v).strip()

def slug_of(name):
    return re.sub(r"[\s/]+", "_", name)

# ---------------- 图标 ----------------
icon_jobs = []  # (url, rel_path)
def want_icon(url, etype, slug):
    if not url or not str(url).startswith("http"):
        return ""
    rel = f"wiki_icons/endfield/{etype}/{slug}.png"
    icon_jobs.append((str(url), rel))
    return rel

def download_icons():
    ok = skip = fail = 0
    for i, (url, rel) in enumerate(icon_jobs):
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
                print("icon FAIL", r.status_code, url[:70], flush=True)
        except Exception as e:
            fail += 1
            print("icon ERR", repr(e)[:60], url[:60], flush=True)
        time.sleep(random.uniform(0.08, 0.2))
    print(f"icons: ok={ok} skip={skip} fail={fail}", flush=True)

# ---------------- sections 构造 ----------------
def sec(title, kv=None, rows=None, text=None):
    d = {"title": title}
    if kv: d["kv"] = {clean(k): clean(v) for k, v in kv if clean(v)}
    if rows: d["rows"] = [[clean(c) for c in row] for row in rows]
    if text: d["text"] = clean(text)[:1500]
    return d

def build_operator(name, o):
    fz, y = o.get("fz") or {}, o.get("yuan") or {}
    bio = fz.get("bio") or {}
    meta_kv = fz.get("metaKV") or {}
    secs = []
    kv = []
    kv += [("稀有度", "★" * (fz.get("rarity") or y.get("rarity") or 0) if (fz.get("rarity") or y.get("rarity")) else ""),
           ("职业", fz.get("profession") or y.get("profession") or ""),
           ("属性", fz.get("element") or y.get("element") or ""),
           ("武器类型", fz.get("weaponType") or y.get("mainAttr", {}).get("weapon") if isinstance(y.get("mainAttr"), dict) else "")]
    # metaKV 可能是 dict 或 [k,v] 行列表
    mk = fz.get("metaKV")
    if isinstance(mk, dict):
        kv += [(k, v) for k, v in mk.items() if k not in ("代号",)]
    elif isinstance(mk, list):
        kv += [(r[0], r[1] if len(r) > 1 else "") for r in mk if isinstance(r, list) and r and clean(r[0]) and clean(r[0]) != "代号"]
    if y.get("cv") or bio.get("cv"):
        cv = y.get("cv") or bio.get("cv")
        if isinstance(cv, dict):
            cv = " / ".join(f"{k.replace('配音', '')} {v}" for k, v in cv.items() if v)
        elif isinstance(cv, list):
            cv = "、".join(clean(x) for x in cv)
        kv.append(("CV", cv))
    if y.get("aliases"):
        kv.append(("别名", "、".join(y["aliases"]) if isinstance(y["aliases"], list) else clean(y["aliases"])))
    if fz.get("faction") or y.get("faction"):
        kv.append(("阵营", fz.get("faction") or y.get("faction")))
    secs.append(sec("基本资料", kv=kv))
    # 基础数值
    stat_rows = []
    for t in (fz.get("statTalents") or []):
        if isinstance(t, dict) and t.get("name"):
            stat_rows.append([t.get("name"), clean(t.get("desc"))])
    basic = y.get("basic") or {}
    if isinstance(basic, dict):
        for row in basic.get("rows") or []:
            if row:
                stat_rows.append([clean(c) for c in row])
    if stat_rows:
        secs.append(sec("基础数值与成长", rows=stat_rows))
    # 技能（fz paramTable：{levelLabels:[Lv1..M3], rows:[{label, values[]}]}）
    for sk in (fz.get("skills") or []):
        title = clean(sk.get("name"))
        pt = sk.get("paramTable") or {}
        prows = []
        if isinstance(pt, dict) and pt.get("rows"):
            lv = pt.get("levelLabels") or []
            note = "等级：" + "、".join(clean(x) for x in lv) if lv else ""
            prows = [[clean(r.get("label")), "  ".join(f"{lv[i] if i < len(lv) else '?'} {clean(v)}" for i, v in enumerate(r.get("values") or []))]
                     for r in pt["rows"] if isinstance(r, dict) and r.get("label")]
            secs.append(sec(f"技能 · {title}", rows=prows, text=clean(sk.get("desc")) + ("\n" + note if note else "")))
        else:
            secs.append(sec(f"技能 · {title}", rows=sk.get("table") or None, text=clean(sk.get("desc"))))
    # 属性天赋（同名多条时编号）
    seen_tal = {}
    for t in (fz.get("attributeTalents") or []):
        if isinstance(t, dict) and t.get("name"):
            seen_tal[t["name"]] = seen_tal.get(t["name"], 0) + 1
            title = t["name"] if seen_tal[t["name"]] == 1 else f"{t['name']} {seen_tal[t['name']]}"
            secs.append(sec(f"属性天赋 · {title}", text=clean(t.get("desc"))))
    # 天赋 / 潜能 / 后勤（yuan）
    ysec = y.get("skillsSection") or {}
    if isinstance(ysec, dict) and ysec.get("tables"):
        for tname, rows in list(ysec["tables"].items())[:6]:
            if rows:
                secs.append(sec(tname, rows=rows))
    pot = fz.get("potentialsRaw") or []
    if pot:
        secs.append(sec("潜能", rows=[[clean(p.get("idx", i + 1)), clean(p.get("name")), clean(p.get("desc"))]
                                     for i, p in enumerate(pot) if isinstance(p, dict)]))
    logi = y.get("logisticsText")
    if logi:
        secs.append(sec("后勤技能", text=logi if isinstance(logi, str) else json.dumps(logi, ensure_ascii=False)))
    mats = y.get("ascensionTable")
    if isinstance(mats, dict) and mats.get("rows"):
        secs.append(sec("精英化材料", rows=mats["rows"]))
    bio = fz.get("bio")
    bio_profile = bio.get("profile") if isinstance(bio, dict) else ""
    if bio_profile or y.get("quote"):
        secs.append(sec("档案简介", text=bio_profile or y.get("quote")))
    return secs

def build_weapon(name, w):
    fz, y = w.get("fz") or {}, {k: v for k, v in w.items() if k != "fz"}
    secs = []
    secs.append(sec("基本资料", kv=[
        ("稀有度", "★" * (fz.get("rarity") or y.get("rarity") or 0)),
        ("类别", y.get("weaponClass") or ""),
        ("攻击曲线", y.get("atkCurve") or ""),
        ("副词条", y.get("subStats") or ""),
        ("推荐", y.get("recommended") or ""),
        ("适配", "、".join(o for o in (fz.get("fitWeapons") or [])) if fz.get("fitWeapons") else ""),
    ]))
    stats = fz.get("stats")
    if stats:
        secs.append(sec("面板数值", rows=stats.get("rows") or []))
    for sk in (fz.get("skills") or []):
        secs.append(sec(f"技能 · {clean(sk.get('name'))}", text=clean(sk.get("desc"))))
    mats = fz.get("materials") or {}
    if isinstance(mats, dict):
        for mk, mv in mats.items():
            if isinstance(mv, list) and mv:
                secs.append(sec(f"培养材料 · {mk}", rows=mv))
    if y.get("flavor") or fz.get("flavor"):
        secs.append(sec("武器描述", text=fz.get("flavor") or y.get("flavor")))
    return secs

def build_gear(name, g):
    secs = [sec("基本资料", kv=[
        ("稀有度", "★" * (g.get("rarity") or 0)),
        ("部位", g.get("slotType") or ""),
        ("部件类型", g.get("partType") or ""),
        ("套组", g.get("suitName") or ""),
        ("等级", g.get("level") or ""),
        ("获取", g.get("source") or ""),
    ])]
    if g.get("stats"):
        secs.append(sec("属性", rows=g["stats"] if isinstance(g["stats"], list) else None))
    if g.get("description"):
        secs.append(sec("效果说明", text=g["description"]))
    if g.get("flavor"):
        secs.append(sec(" flavor ", text=g["flavor"]))
    mats = g.get("materials")
    if isinstance(mats, list) and mats:
        secs.append(sec("制造材料", rows=mats))
    return secs

def build_enemy(name, e):
    secs = [sec("基本资料", kv=[
        ("类别", e.get("displayType") or ""),
        ("称号", e.get("title") or ""),
    ])]
    if e.get("stats"):
        secs.append(sec("数值", rows=e["stats"]))
    if e.get("combatStats"):
        secs.append(sec("战斗数值", rows=e["combatStats"]))
    if e.get("resistances"):
        secs.append(sec("抗性", rows=e["resistances"]))
    if e.get("abilities"):
        secs.append(sec("能力", rows=e["abilities"] if isinstance(e["abilities"], list) and e["abilities"] and isinstance(e["abilities"][0], list) else None,
                        text=json.dumps(e["abilities"], ensure_ascii=False)[:800] if e["abilities"] else None))
    if e.get("drops"):
        secs.append(sec("掉落", rows=e["drops"] if isinstance(e["drops"], list) and e["drops"] and isinstance(e["drops"][0], list) else None,
                        text=json.dumps(e["drops"], ensure_ascii=False)[:800] if e["drops"] else None))
    if e.get("tips"):
        secs.append(sec("应对提示", text=json.dumps(e["tips"], ensure_ascii=False)[:700]))
    return secs

def build_item(name, it):
    secs = [sec("物品信息", kv=[("分类", it.get("category") or "")], text=it.get("body"))]
    gems = it.get("gems")
    if isinstance(gems, dict) and gems:
        secs.append(sec("刻写参数", kv=[(k, v) for k, v in gems.items() if not isinstance(v, (list, dict))]))
    return secs

def build_pool(name, p):
    up = "、".join(f"{u.get('name')}({clean(u.get('rarity'))}★)" for u in (p.get("up") or []))
    secs = [sec("卡池信息", kv=[
        ("类型", p.get("typeLabel") or p.get("poolType") or ""),
        ("UP", up),
        ("单抽", p.get("costSingle") or ""),
        ("十连", p.get("costTen") or ""),
        ("时间", f"{p.get('open') or ''} ~ {p.get('close') or ''}"),
    ])]
    return secs

def build_dungeon(name, d):
    secs = [sec("副本信息", kv=[
        ("BOSS", d.get("bossName") or ""),
        ("类别", d.get("category") or ""),
        ("系列", d.get("seriesName") or ""),
        ("推荐等级", f"{d.get('minRecLv') or '?'} ~ {d.get('maxRecLv') or '?'}"),
    ])]
    if d.get("intro"):
        secs.append(sec("简介", text=d["intro"]))
    if d.get("stages"):
        secs.append(sec("关卡", rows=[[s.get("title") or "", s.get("recommendedLevel") or "", (s.get("description") or "")[:200]]
                                     for s in d["stages"]]))
    return secs

def build_doc(name, doc, group):
    secs = []
    if doc.get("quote"):
        secs.append(sec("", text=doc["quote"]))
    for t, s in (doc.get("sections") or {}).items():
        secs.append(sec(t, rows=s.get("tables") or None, text=s.get("text")))
    return secs

# ---------------- 组装 entries ----------------
rows = []  # (type, id, name, subtitle, category, rarity, tags, icon, summary, content_json, source_url, sort)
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
                 icon, (y.get("quote") or fz.get("bio", {}).get("profile") or "")[:140],
                 json.dumps(secs, ensure_ascii=False), "https://www.fz.wiki/wiki/" + o.get("yuan", {}).get("title", name), 0))

for name, w in merged["weapons"].items():
    fz, y = w.get("fz") or {}, {k: v for k, v in w.items() if k != "fz"}
    rar = fz.get("rarity") or y.get("rarity") or 0
    wc = y.get("weaponClass") or ""
    icon = want_icon(fz.get("icon"), "weapon", slug_of(name))
    secs = build_weapon(name, w)
    rows.append(("weapon", slug_of(name), name, wc, wc, int(rar or 0), "", icon,
                 clean(y.get("flavor"))[:140], json.dumps(secs, ensure_ascii=False),
                 "https://www.fz.wiki/wiki/武器/" + name, 0))

for name, g in merged["equipment"].items():
    icon = want_icon(g.get("icon"), "gear", slug_of(name))
    secs = build_gear(name, g)
    rows.append(("gear", slug_of(name), name, f"{g.get('suitName') or ''} · {g.get('slotType') or ''}".strip(" ·"),
                 g.get("partType") or "", int(g.get("rarity") or 0), "", icon, clean(g.get("description"))[:140],
                 json.dumps(secs, ensure_ascii=False), "https://www.fz.wiki/wiki/" + clean(g.get("title") or "装备/" + name), 0))

for name, e in merged["enemies"].items():
    icon = want_icon(e.get("icon"), "enemy", slug_of(name))
    secs = build_enemy(name, e)
    rows.append(("enemy", slug_of(name), name, e.get("displayType") or "", e.get("displayType") or "",
                 0, "", icon, "", json.dumps(secs, ensure_ascii=False),
                 "https://www.fz.wiki/wiki/敌人/" + name, 0))

for name, it in merged["items"].items():
    # 名称取最后一段（"物品/A/B" → "B"），避免子路径条目重复
    disp_name = name.split("/")[-1] if "/" in name else name
    if disp_name in built_names:
        continue
    built_names.add(disp_name)
    secs = build_item(disp_name, it)
    cat = (it.get("category") or "").split(" / ")[0]
    rows.append(("item", slug_of(disp_name), disp_name, it.get("category") or "", cat, 0, "", "", it.get("summary") or "",
                 json.dumps(secs, ensure_ascii=False), "", 0))

for p in merged["gacha"]["pools"]:
    name = p.get("name") or p.get("poolId")
    secs = build_pool(name, p)
    rows.append(("pool", clean(p.get("poolId")) or slug_of(name), name, p.get("typeLabel") or "", p.get("typeLabel") or "",
                 0, "", "", (p.get("open") or "")[:60], json.dumps(secs, ensure_ascii=False),
                 "https://www.fz.wiki/wiki/卡池/" + name, 0))

for name, d in merged["dungeons"].items():
    title = d.get("title") or name
    secs = build_dungeon(name, d)
    rows.append(("dungeon", slug_of(title), title.split("/")[-1] if "/" in title else title,
                 d.get("category") or "", d.get("category") or "", 0, "", "", clean(d.get("intro"))[:140],
                 json.dumps(secs, ensure_ascii=False), "", 0))

doc_groups = [
    ("systems", "游戏系统", merged["systems"]),
    ("aic", "集成工业", merged["aic"]),
    ("missions", "任务", merged["missions"]),
    ("community", "社区与版本", merged["community"]),
]
for key, group, src in doc_groups:
    for slug, doc in src.items():
        secs = build_doc(slug, doc, group)
        title = doc.get("title") or slug
        rows.append(("doc", slug, title, group, group, 0, "", "", doc.get("quote") or "",
                     json.dumps(secs, ensure_ascii=False), "https://yuanaruru.com/endfield-wiki/zh-cn", 0))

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
    "data_note": "数据整理自 fz.wiki 与 yuanaruru 终末地维基（游戏数据版本 %s），仅保存结构化文本与图标用于离线速查；原文、图片与攻略版权归原作者及原站所有。详情页可跳转原页面。" % DATA_VERSION,
    "count_characters": str(counts.get("operator", 0)),
    "count_equipment": str(counts.get("gear", 0)),
    "count_sets": str(counts.get("weapon", 0)),
    "count_materials": str(counts.get("item", 0)),
    "count_guides": str(counts.get("doc", 0)),
    "count_builds": str(counts.get("dungeon", 0)),
    "count_build_chars": "0",
    "count_loadouts": str(counts.get("pool", 0)),
    "entry_types": json.dumps(entry_types, ensure_ascii=False),
    "data_version": DATA_VERSION,
}
for k, v in meta.items():
    conn.execute("INSERT OR REPLACE INTO meta (key,value) VALUES (?,?)", (k, v))
conn.execute("PRAGMA user_version = %d" % SCHEMA_VERSION)
conn.commit()
conn.execute("VACUUM")
conn.close()
print("db written:", DB_PATH, f"{os.path.getsize(DB_PATH)/1024/1024:.1f} MB", flush=True)

# ---------------- 图标下载 ----------------
download_icons()
