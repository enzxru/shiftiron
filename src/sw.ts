/// <reference lib="webworker" />
import { clientsClaim } from "workbox-core";
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute } from "workbox-precaching";
import { NavigationRoute, registerRoute } from "workbox-routing";

declare const self: ServiceWorkerGlobalScope;

const base = import.meta.env.BASE_URL;
const home = new URL(base, self.location.origin).href;
const icon = `${base}icon-192.png`;

precacheAndRoute(self.__WB_MANIFEST);
registerRoute(new NavigationRoute(createHandlerBoundToURL(`${base}index.html`)));
cleanupOutdatedCaches();
self.skipWaiting();
clientsClaim();

type ReminderRecord = {
  enabled: boolean;
  time: string;
  title: string;
  body: string;
  lastFiredOn: string;
};

const DB_NAME = "shiftiron";

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, 1);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains("exercises")) {
        db.createObjectStore("exercises", { keyPath: "id" });
      }
      if (!db.objectStoreNames.contains("programs")) {
        db.createObjectStore("programs", { keyPath: "id" });
      }
      if (!db.objectStoreNames.contains("sessions")) {
        const store = db.createObjectStore("sessions", { keyPath: "id" });
        store.createIndex("by-date", "date");
      }
      if (!db.objectStoreNames.contains("kv")) db.createObjectStore("kv");
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

function readReminder(db: IDBDatabase): Promise<ReminderRecord | null> {
  return new Promise((resolve, reject) => {
    const tx = db.transaction("kv", "readonly");
    const request = tx.objectStore("kv").get("reminder");
    request.onsuccess = () => {
      const value = request.result as ReminderRecord | undefined;
      resolve(value ?? null);
    };
    request.onerror = () => reject(request.error);
  });
}

function writeFired(db: IDBDatabase, reminder: ReminderRecord): Promise<void> {
  return new Promise((resolve, reject) => {
    const tx = db.transaction("kv", "readwrite");
    tx.objectStore("kv").put(reminder, "reminder");
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

function localDate(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${month}-${day}`;
}

function due(time: string, now: Date): boolean {
  const match = /^(\d{2}):(\d{2})$/.exec(time);
  if (!match) return false;
  const target = new Date(now);
  target.setHours(Number(match[1]), Number(match[2]), 0, 0);
  const delta = now.getTime() - target.getTime();
  return delta >= 0 && delta <= 40 * 60 * 1000;
}

async function tick(): Promise<void> {
  const db = await openDb();
  const reminder = await readReminder(db);
  if (!reminder?.enabled) return;
  const today = localDate(new Date());
  if (reminder.lastFiredOn === today) return;
  if (!due(reminder.time, new Date())) return;
  await self.registration.showNotification(reminder.title || "ShiftIron", {
    body: reminder.body,
    icon,
    badge: icon,
    tag: "shiftiron-tonight",
    data: { url: base },
  });
  await writeFired(db, { ...reminder, lastFiredOn: today });
}

self.addEventListener("periodicsync", (event) => {
  const tagged = event as ExtendableEvent & { tag?: string };
  if (tagged.tag === "shiftiron-reminder") tagged.waitUntil(tick());
});

self.addEventListener("message", (event) => {
  const data = event.data as { type?: string } | undefined;
  if (data?.type === "tick") event.waitUntil(tick());
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clients) => {
      const existing = clients.find((client) => client.url.startsWith(home));
      if (existing) return existing.focus();
      return self.clients.openWindow(home);
    }),
  );
});
