"use client";

export function PulseStrip({
  active,
  down,
  total,
}: {
  active: number;
  down: number;
  total: number;
}) {
  const allOperational = down === 0 && total > 0;
  const headline =
    total === 0
      ? "Sem monitores ainda"
      : allOperational
      ? "Tudo operacional"
      : `${down} ${down === 1 ? "interrupção" : "interrupções"} detectada${down === 1 ? "" : "s"}`;

  const lineColor = total === 0 ? "hsl(var(--muted-foreground))" : allOperational ? "hsl(var(--signal-up))" : "hsl(var(--signal-down))";

  return (
    <div className="surface relative overflow-hidden rounded-xl border border-border bg-panel">
      <svg
        viewBox="0 0 800 90"
        preserveAspectRatio="none"
        className="absolute inset-0 h-full w-full"
        aria-hidden="true"
      >
        {/* Calm base wave */}
        <path
          d="M-20 45 C 60 20, 100 20, 180 45 S 300 70, 380 45 S 500 20, 580 45 S 700 70, 780 45 S 860 20, 900 45"
          fill="none"
          stroke={lineColor}
          strokeOpacity="0.14"
          strokeWidth="2"
        />
        {/* Traveling highlight along the same curve */}
        <path
          d="M-20 45 C 60 20, 100 20, 180 45 S 300 70, 380 45 S 500 20, 580 45 S 700 70, 780 45 S 860 20, 900 45"
          fill="none"
          stroke={lineColor}
          strokeOpacity="0.55"
          strokeWidth="2.5"
          strokeLinecap="round"
          className="animate-wave-travel"
        />
      </svg>

      <div className="relative flex flex-col gap-5 px-6 py-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 className="font-display text-2xl font-semibold tracking-tight">{headline}</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            Verificações contínuas dos seus endpoints
          </p>
        </div>

        <div className="flex items-center gap-6 sm:gap-8">
          <Stat label="Ativos" value={active} tone="up" />
          <Stat label="Fora do ar" value={down} tone={down > 0 ? "down" : "default"} />
          <Stat label="Total" value={total} tone="default" />
        </div>
      </div>
    </div>
  );
}

function Stat({
  label,
  value,
  tone,
}: {
  label: string;
  value: number;
  tone: "up" | "down" | "default";
}) {
  const color =
    tone === "up" ? "text-signal-up" : tone === "down" ? "text-signal-down" : "text-foreground";
  return (
    <div className="text-right">
      <div className={`font-data text-2xl font-medium ${color}`}>{value}</div>
      <div className="text-xs text-muted-foreground">{label}</div>
    </div>
  );
}
