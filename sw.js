// 인터넷이 되면 새 파일을, 안 되면 저장해 둔 파일을 쓴다.
const CACHE = "pause-app-v2";
const FILES = ["./", "index.html", "style.css", "logic.js", "db.js", "art.js", "app.js", "fonts/NanumSquareRoundB.woff2", "fonts/NanumSquareRoundEB.woff2", "manifest.webmanifest", "icon-192.png", "icon-512.png"];
self.addEventListener("install", (e) => e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)).then(() => self.skipWaiting())));
self.addEventListener("activate", (e) => e.waitUntil(self.clients.claim()));
self.addEventListener("fetch", (e) => {
  if (e.request.method !== "GET" || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(fetch(e.request).then((r) => {
    if (r.ok) { const copy = r.clone(); e.waitUntil(caches.open(CACHE).then((c) => c.put(e.request, copy))); }
    return r;
  }).catch(async () => (await caches.match(e.request, { ignoreSearch: true })) || Response.error()));
});
