import { FUEL } from "@/types.ts";

export function ShiftFuelCard() {
  return (
    <section className="rounded-2xl border border-border bg-card p-4">
      <div className="flex items-baseline justify-between gap-3">
        <h2 className="text-sm font-semibold tracking-wide text-steel uppercase">
          ShiftFuel
        </h2>
        <p className="nums text-sm text-foreground">{FUEL.kcal.toLocaleString()} kcal ceiling</p>
      </div>
      <dl className="mt-3 grid grid-cols-3 gap-2">
        <Macro label="Protein" value={`${FUEL.protein} g`} />
        <Macro label="Carbs" value={`${FUEL.carbs} g`} />
        <Macro label="Fat" value={`${FUEL.fat} g`} />
      </dl>
      <div className="mt-3">
        <div className="mb-1 flex justify-between text-[11px] tracking-wide text-muted-foreground uppercase">
          <span>Fat target</span>
          <span className="text-warn">Hard stop {FUEL.fatGuardrail} g</span>
        </div>
        <div className="h-1.5 overflow-hidden rounded-full bg-secondary">
          <div className="h-full w-[82%] rounded-full bg-cyan" />
        </div>
      </div>
      <ul className="mt-3 space-y-1.5 text-sm leading-5 text-muted-foreground">
        <li>Late meal stays low-fat: whey isolate, 0% Greek yogurt, rice cakes, cream of rice, banana, applesauce.</li>
        <li>Skip fried food and heavy cheese after the shift. On retatrutide, fat slows the meal and nausea shows up faster.</li>
        <li>These are the daily limits stored on this phone. ShiftIron does not track meals.</li>
      </ul>
    </section>
  );
}

function Macro({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl bg-obsidian px-2 py-2 text-center">
      <dt className="text-[11px] tracking-wide text-muted-foreground uppercase">{label}</dt>
      <dd className="nums mt-0.5 text-base font-semibold text-foreground">{value}</dd>
    </div>
  );
}
