// Quem instalou a versão lite em /app/ tem um service worker aqui. Esta versão apaga
// o cache antigo (só o "metro-ceara-v…", o de /horarios/ é outro), se desregistra e
// recarrega as abas abertas, que então caem no index.html que leva a /horarios/.
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (e) => {
  e.waitUntil((async () => {
    for (const nome of await caches.keys()) if (nome.startsWith("metro-ceara-")) await caches.delete(nome);
    await self.registration.unregister();
    for (const c of await self.clients.matchAll({ type: "window" })) c.navigate(c.url);
  })());
});
