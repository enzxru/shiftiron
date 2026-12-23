import { Dumbbell, History, Layers, Settings } from "lucide-react";
import { useEffect, useState, type ReactNode } from "react";
import { HistoryScreen } from "@/screens/HistoryScreen.tsx";
import { DayEditor, ProgramEditor, ProgramsScreen } from "@/screens/ProgramsScreen.tsx";
import { SettingsScreen } from "@/screens/SettingsScreen.tsx";
import { TodayScreen } from "@/screens/TodayScreen.tsx";
import { WorkoutScreen } from "@/screens/WorkoutScreen.tsx";
import { primeAudio } from "@/lib/audio.ts";
import { reminderDue, todayISO } from "@/lib/dates.ts";
import { reminderCopy } from "@/lib/training.ts";
import { StoreProvider, useStore } from "@/state/store.tsx";

type Route =
  | { screen: "today" | "programs" | "history" | "settings" | "workout" }
  | { screen: "program"; programId: string }
  | { screen: "day"; programId: string; dayId: string };

export function App() {
  return (
    <StoreProvider>
      <Shell />
    </StoreProvider>
  );
}

function Shell() {
  const store = useStore();
  const [route, setRoute] = useState<Route>({ screen: "today" });
  const [finishedBanner, setFinishedBanner] = useState<string | null>(null);

  useEffect(() => {
    const unlock = () => primeAudio();
    window.addEventListener("pointerdown", unlock, { once: true });
    return () => window.removeEventListener("pointerdown", unlock);
  }, []);

  useEffect(() => {
    window.scrollTo({ top: 0, behavior: "instant" });
  }, [route]);

  useEffect(() => {
    if (!finishedBanner) return;
    const timer = window.setTimeout(() => setFinishedBanner(null), 5000);
    return () => window.clearTimeout(timer);
  }, [finishedBanner]);

  useEffect(() => {
    if (!store.settings.reminderEnabled) return;
    if (typeof Notification === "undefined" || Notification.permission !== "granted") return;
    const tick = () => {
      if (store.settings.lastReminderOn === todayISO()) return;
      if (!reminderDue(store.settings.reminderTime)) return;
      const copy = reminderCopy(store.activeProgram, store.settings.shiftLoad);
      void (async () => {
        const options: NotificationOptions = {
          body: copy.body,
          icon: `${import.meta.env.BASE_URL}icon-192.png`,
          badge: `${import.meta.env.BASE_URL}icon-192.png`,
          tag: "shiftiron-tonight",
        };
        const registration =
          "serviceWorker" in navigator
            ? await navigator.serviceWorker.getRegistration(import.meta.env.BASE_URL)
            : undefined;
        if (registration) await registration.showNotification(copy.title, options);
        else new Notification(copy.title, options);
        store.markReminded(todayISO());
      })();
    };
    tick();
    const timer = window.setInterval(tick, 20_000);
    return () => window.clearInterval(timer);
  }, [store]);

  const top = route.screen === "program" || route.screen === "day" ? "programs" : route.screen === "workout" ? "today" : route.screen;

  const showActiveBanner = Boolean(store.activeSession && route.screen !== "workout");

  return (
    <div className="mx-auto min-h-dvh w-full max-w-[480px]">
      <main className={`px-4 pt-[max(0.5rem,env(safe-area-inset-top))] ${showActiveBanner ? "pb-40" : "pb-28"}`}>
        {finishedBanner && route.screen === "today" ? (
          <div
            role="status"
            className="mb-3 flex items-center justify-between gap-3 rounded-2xl border border-ok/40 bg-ok/10 px-4 py-3 text-sm text-ok"
          >
            <span>{finishedBanner}</span>
            <button
              type="button"
              onClick={() => setFinishedBanner(null)}
              className="text-xs font-semibold text-ok/80 hover:text-ok"
            >
              Dismiss
            </button>
          </div>
        ) : null}
        {route.screen === "today" ? (
          <TodayScreen
            onStart={(date, dayId) => {
              const id = store.startSession(date, dayId);
              if (id) setRoute({ screen: "workout" });
            }}
            onPlans={() => setRoute({ screen: "programs" })}
            onHistory={() => setRoute({ screen: "history" })}
          />
        ) : null}
        {route.screen === "workout" ? (
          <WorkoutScreen
            onDone={(summary) => {
              if (summary) setFinishedBanner(summary);
              setRoute({ screen: "today" });
            }}
          />
        ) : null}
        {route.screen === "programs" ? (
          <ProgramsScreen onOpenProgram={(programId) => setRoute({ screen: "program", programId })} />
        ) : null}
        {route.screen === "program" ? (
          <ProgramEditor
            programId={route.programId}
            onBack={() => setRoute({ screen: "programs" })}
            onOpenDay={(dayId) => setRoute({ screen: "day", programId: route.programId, dayId })}
          />
        ) : null}
        {route.screen === "day" ? (
          <DayEditor
            programId={route.programId}
            dayId={route.dayId}
            onBack={() => setRoute({ screen: "program", programId: route.programId })}
          />
        ) : null}
        {route.screen === "history" ? <HistoryScreen /> : null}
        {route.screen === "settings" ? <SettingsScreen /> : null}
      </main>
      {showActiveBanner && store.activeSession ? (
        <button
          type="button"
          onClick={() => setRoute({ screen: "workout" })}
          className="fixed bottom-[calc(4.75rem+env(safe-area-inset-bottom))] left-1/2 z-30 flex w-[min(100%-2rem,448px)] -translate-x-1/2 items-center justify-between rounded-xl bg-cyan px-4 py-3 text-left text-sm font-semibold text-primary-foreground shadow-lg"
        >
          <span>Session in progress · {store.activeSession.dayName}</span>
          <span className="text-xs font-semibold opacity-80">Resume →</span>
        </button>
      ) : null}
      <nav className="fixed bottom-0 left-1/2 z-40 w-full max-w-[480px] -translate-x-1/2 border-t border-border bg-obsidian/95 px-2 pt-1.5 pb-[max(0.5rem,env(safe-area-inset-bottom))] backdrop-blur">
        <div className="grid grid-cols-4 gap-1">
          <NavButton label="Today" icon={<Dumbbell className="size-5" />} selected={top === "today"} onClick={() => setRoute({ screen: "today" })} />
          <NavButton label="Plans" icon={<Layers className="size-5" />} selected={top === "programs"} onClick={() => setRoute({ screen: "programs" })} />
          <NavButton label="Log" icon={<History className="size-5" />} selected={top === "history"} onClick={() => setRoute({ screen: "history" })} />
          <NavButton label="Settings" icon={<Settings className="size-5" />} selected={top === "settings"} onClick={() => setRoute({ screen: "settings" })} />
        </div>
      </nav>
    </div>
  );
}

function NavButton({
  label,
  icon,
  selected,
  onClick,
}: {
  label: string;
  icon: ReactNode;
  selected: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      aria-current={selected ? "page" : undefined}
      onClick={onClick}
      className={`flex h-14 flex-col items-center justify-center gap-1 rounded-xl text-[11px] font-medium transition-colors ${
        selected ? "text-cyan" : "text-muted-foreground hover:text-foreground"
      }`}
    >
      <span
        className={`flex h-7 w-12 items-center justify-center rounded-full transition-colors ${
          selected ? "bg-cyan/15" : ""
        }`}
      >
        {icon}
      </span>
      {label}
    </button>
  );
}
