/**
 * GameWIKIS 静态站点 Worker。
 *
 * 本文件由 scripts/build_worker.py 从 site/ 目录生成，**不要手改**。
 * 需要改公告或更新清单时，改 site/ 下的文件后重新生成并部署。
 */

const FILES = /*__FILES__*/ {};

const TYPES = {
  md: "text/markdown; charset=utf-8",
  json: "application/json; charset=utf-8",
  html: "text/html; charset=utf-8",
  txt: "text/plain; charset=utf-8",
  png: "image/png",
  ico: "image/x-icon",
  svg: "image/svg+xml",
};

const COMMON_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
  "Access-Control-Allow-Headers": "*",
  // 客户端自己带 no-cache，这里再兜一层，避免 CDN 缓存住旧公告
  "Cache-Control": "no-cache, no-store, must-revalidate",
};

function contentType(name) {
  const ext = name.split(".").pop().toLowerCase();
  return TYPES[ext] || "application/octet-stream";
}

function indexPage(names) {
  const rows = names
    .map(
      (n) =>
        `<li><a href="/${n}">${n}</a><span>${(FILES[n].length / 1024).toFixed(1)} KB</span></li>`
    )
    .join("");
  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>GameWIKIS</title>
<style>
  :root { --accent: #0D9488; --border: #E4E4E7; --text: #18181B; --muted: #71717A; }
  * { box-sizing: border-box; }
  body { margin: 0; padding: 48px 20px; background: #FFF; color: var(--text);
         font: 15px/1.7 -apple-system, "Segoe UI", "Microsoft YaHei", sans-serif; }
  main { max-width: 620px; margin: 0 auto; }
  h1 { font-size: 22px; margin: 0 0 6px; }
  p.sub { color: var(--muted); margin: 0 0 24px; font-size: 13px; }
  ul { list-style: none; margin: 0; padding: 0; border: 1px solid var(--border);
       border-radius: 12px; overflow: hidden; }
  li { display: flex; justify-content: space-between; align-items: center;
       padding: 12px 16px; border-top: 1px solid var(--border); }
  li:first-child { border-top: none; }
  a { color: var(--accent); text-decoration: none; font-weight: 500; }
  a:hover { text-decoration: underline; }
  span { color: var(--muted); font-size: 12px; }
</style>
</head>
<body>
<main>
  <h1>GameWIKIS</h1>
  <p class="sub">公告与更新清单静态文件</p>
  <ul>${rows}</ul>
</main>
</body>
</html>`;
}

export default {
  async fetch(request) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: COMMON_HEADERS });
    }
    if (request.method !== "GET" && request.method !== "HEAD") {
      return new Response("Method Not Allowed", {
        status: 405,
        headers: { ...COMMON_HEADERS, Allow: "GET, HEAD, OPTIONS" },
      });
    }

    let path = decodeURIComponent(url.pathname);
    if (path !== "/" && path.endsWith("/")) path = path.slice(0, -1);
    const key = path.replace(/^\/+/, "");

    if (key === "" || key === "index.html") {
      const home = FILES["index.html"];
      return new Response(home !== undefined ? home : indexPage(Object.keys(FILES).sort()), {
        headers: { ...COMMON_HEADERS, "Content-Type": TYPES.html },
      });
    }

    // 原有的静态文件列表保留在 /files，避免影响老书签
    if (key === "files") {
      return new Response(indexPage(Object.keys(FILES).sort()), {
        headers: { ...COMMON_HEADERS, "Content-Type": TYPES.html },
      });
    }

    const body = FILES[key];
    if (body === undefined) {
      return new Response("Not Found\n", {
        status: 404,
        headers: { ...COMMON_HEADERS, "Content-Type": TYPES.txt },
      });
    }

    return new Response(body, {
      headers: { ...COMMON_HEADERS, "Content-Type": contentType(key) },
    });
  },
};
