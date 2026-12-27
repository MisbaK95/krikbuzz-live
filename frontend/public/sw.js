// Offline support: the app shell and the last scorecard. Live data always comes from the network first.
const CACHE = 'krikbuzz-v1';

self.addEventListener('install', (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE);
    const page = await fetch('/', { cache: 'reload' });
    const html = await page.clone().text();
    await cache.put('/', page);
    const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((m) => m[1]);
    await cache.addAll([...assets, '/manifest.webmanifest', '/icon-192.png']);
    await self.skipWaiting();
  })());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    for (const key of await caches.keys()) if (key !== CACHE) await caches.delete(key);
    await self.clients.claim();
  })());
});

self.addEventListener('fetch', (event) => {
  const { request } = event;
  const url = new URL(request.url);
  if (request.method !== 'GET' || url.origin !== location.origin) return;
  if (url.pathname.startsWith('/assets/')) {
    event.respondWith(caches.match(request).then((hit) => hit || save(request)));
  } else if (request.mode === 'navigate') {
    event.respondWith(save(request, '/').catch(() => caches.match('/')));
  } else if (url.pathname === '/api/matches/demo/scorecard' || url.pathname === '/manifest.webmanifest' || url.pathname.startsWith('/icon-')) {
    event.respondWith(save(request).catch(() => caches.match(request).then((hit) => hit || Response.error())));
  }
});

async function save(request, key = request) {
  const response = await fetch(request);
  if (response.ok) (await caches.open(CACHE)).put(key, response.clone());
  return response;
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil(self.clients.matchAll({ type: 'window' }).then((list) => (list[0] ? list[0].focus() : self.clients.openWindow('/'))));
});
