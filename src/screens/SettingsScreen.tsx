import { Volume2 } from "lucide-react";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import { alertRestDone } from "@/lib/audio.ts";
import { reminderCopy } from "@/lib/training.ts";
import { useStore } from "@/state/store.tsx";

type InstallPrompt = Event & {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: string }>;
};

export function SettingsScreen() {
  const store = useStore();
  const [permission, setPermission] = useState<NotificationPermission | "unsupported">(
    typeof Notification === "undefined" ? "unsupported" : Notification.permission,
  );
  const [message, setMessage] = useState<string | null>(null);
  const [install, setInstall] = useState<InstallPrompt | null>(null);
  const standalone =
    window.matchMedia("(display-mode: standalone)").matches ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true;

  useEffect(() => {
    const onPrompt = (event: Event) => {
      event.preventDefault();
      setInstall(event as InstallPrompt);
    };
    window.addEventListener("beforeinstallprompt", onPrompt);
    return () => window.removeEventListener("beforeinstallprompt", onPrompt);
  }, []);

  const ask = async () => {
    if (typeof Notification === "undefined") {
      setMessage("This browser does not expose notifications.");
      return;
    }
    setMessage("Asking the browser for notification permission…");
    const result = await Notification.requestPermission();
    setPermission(result);
    if (result === "granted") {
      store.updateSettings({ reminderEnabled: true });
      await armPeriodicSync();
      setMessage("Notifications are on. Send a test before you count on the 10:15 nudge.");
    } else {
      setMessage("Permission stayed off. You can still log workouts. The reminder will not appear.");
    }
  };

  const test = async () => {
    if (permission !== "granted") {
      setMessage("Allow notifications first.");
      return;
    }
    const copy = reminderCopy(store.activeProgram, store.settings.shiftLoad);
    await showNote(`${copy.title} (test)`, copy.body, "shiftiron-test");
  };

  const download = () => {
    const backup = store.exportBackup();
    const blob = new Blob([JSON.stringify(backup, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `shiftiron-${backup.exportedAt.slice(0, 10)}.json`;
    link.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="flex flex-col gap-4 pt-1">
      <header>
        <p className="text-[11px] tracking-[0.18em] text-cyan uppercase">Phone</p>
        <h1 className="text-3xl font-semibold">Settings</h1>
      </header>

      <section className="rounded-2xl border border-border bg-card p-4">
        <h2 className="text-lg font-semibold">Rest timer</h2>
        <p className="mt-1 text-sm leading-6 text-muted-foreground">
          Default rest used when an exercise doesn't set its own, plus a chime and vibration check.
        </p>
        <div className="mt-3 grid grid-cols-4 gap-2">
          {[60, 90, 120, 150].map((seconds) => (
            <Button
              key={seconds}
              type="button"
              variant={store.settings.restSeconds === seconds ? "default" : "outline"}
              size="touch"
              className="px-0"
              onClick={() => store.updateSettings({ restSeconds: seconds })}
            >
              {seconds}s
            </Button>
          ))}
        </div>
        <Button
          type="button"
          variant="outline"
          size="touch"
          className="mt-2 w-full"
          onClick={() => {
            alertRestDone();
            setMessage("Played the rest-done chime (and vibration if supported).");
          }}
        >
          <Volume2 className="size-4 text-cyan" />
          Test rest chime
        </Button>
      </section>

      <section className="rounded-2xl border border-border bg-card p-4">
        <h2 className="text-lg font-semibold">Workout reminder</h2>
        <p className="mt-1 text-sm leading-6 text-muted-foreground">
          Names tonight's day. It fires while ShiftIron is open, and when Chrome wakes the service worker around the time you pick. Send a test on the Galaxy before you trust it.
        </p>
        <div className="mt-3 flex gap-2">
          <Button
            type="button"
            variant={store.settings.reminderTime === "22:15" ? "default" : "outline"}
            size="touch"
            className="flex-1"
            onClick={() => store.updateSettings({ reminderTime: "22:15" })}
          >
            10:15 PM
          </Button>
          <Button
            type="button"
            variant={store.settings.reminderTime === "22:45" ? "default" : "outline"}
            size="touch"
            className="flex-1"
            onClick={() => store.updateSettings({ reminderTime: "22:45" })}
          >
            10:45 PM
          </Button>
        </div>
        <div className="mt-3 grid gap-1.5">
          <Label htmlFor="reminder-time">Custom time</Label>
          <Input
            id="reminder-time"
            type="time"
            value={store.settings.reminderTime}
            onChange={(event) => store.updateSettings({ reminderTime: event.target.value })}
            className="h-12 w-full rounded-xl bg-obsidian px-3"
          />
        </div>
        <p className="mt-2 text-xs text-muted-foreground">Permission: {permission}</p>
        <div className="mt-3 flex flex-col gap-2">
          <Button type="button" size="touch" onClick={() => void ask()}>
            {store.settings.reminderEnabled ? "Notifications enabled" : "Allow notifications"}
          </Button>
          <Button
            type="button"
            variant="outline"
            size="touch"
            onClick={() => store.updateSettings({ reminderEnabled: !store.settings.reminderEnabled })}
          >
            {store.settings.reminderEnabled ? "Turn reminder off" : "Turn reminder on"}
          </Button>
          <Button type="button" variant="outline" size="touch" onClick={() => void test()}>
            Send test notification
          </Button>
        </div>
        {message ? <p className="mt-3 text-sm text-steel">{message}</p> : null}
      </section>

      <section className="rounded-2xl border border-border bg-card p-4">
        <h2 className="text-lg font-semibold">Backup</h2>
        <p className="mt-1 text-sm leading-6 text-muted-foreground">
          Programs, custom exercises, logs, and settings live in IndexedDB on this phone. Export a JSON file before you clear browser data.
        </p>
        <div className="mt-3 flex flex-col gap-2">
          <Button type="button" size="touch" onClick={download}>
            Export JSON
          </Button>
          <label
            htmlFor="import-file"
            className="inline-flex h-12 cursor-pointer items-center justify-center gap-2 rounded-xl border border-input bg-input/30 px-4 text-base font-medium transition-all select-none hover:bg-input/50"
          >
            Import JSON
          </label>
          <input
            id="import-file"
            type="file"
            accept="application/json"
            className="sr-only"
            onChange={(event) => {
              const file = event.target.files?.[0];
              event.target.value = "";
              if (!file) return;
              file
                .text()
                .then((text) => {
                  const error = store.importBackup(text);
                  setMessage(error ?? "Backup imported. This phone now uses that file.");
                })
                .catch(() => setMessage("Could not read that file."));
            }}
          />
        </div>
      </section>

      <section className="rounded-2xl border border-border bg-card p-4">
        <h2 className="text-lg font-semibold">Home screen</h2>
        {standalone ? (
          <p className="mt-1 text-sm text-muted-foreground">ShiftIron is already installed on this phone.</p>
        ) : install ? (
          <Button
            type="button"
            size="touch"
            className="mt-3 w-full"
            onClick={() => {
              void install.prompt().then(() => setInstall(null));
            }}
          >
            Add to Home screen
          </Button>
        ) : (
          <p className="mt-1 text-sm leading-6 text-muted-foreground">
            On the Galaxy, open the Chrome menu and choose Add to Home screen. It launches full screen and keeps working offline.
          </p>
        )}
      </section>
    </div>
  );
}

async function armPeriodicSync(): Promise<void> {
  if (!("serviceWorker" in navigator)) return;
  const registration = await navigator.serviceWorker.ready;
  const periodic = (
    registration as ServiceWorkerRegistration & {
      periodicSync?: { register: (tag: string, options: { minInterval: number }) => Promise<void> };
    }
  ).periodicSync;
  if (!periodic) return;
  try {
    await periodic.register("shiftiron-reminder", { minInterval: 60 * 60 * 1000 });
  } catch {
    // Chrome only allows periodic sync after the site has been used for a while.
  }
}

async function showNote(title: string, body: string, tag: string): Promise<void> {
  const options: NotificationOptions = {
    body,
    icon: `${import.meta.env.BASE_URL}icon-192.png`,
    badge: `${import.meta.env.BASE_URL}icon-192.png`,
    tag,
  };
  if ("serviceWorker" in navigator) {
    const registration = await navigator.serviceWorker.getRegistration(import.meta.env.BASE_URL);
    if (registration) {
      await registration.showNotification(title, options);
      return;
    }
  }
  new Notification(title, options);
}
