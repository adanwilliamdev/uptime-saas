import { cn } from "@/lib/utils";
import type { MonitorStatus } from "@/types";

const STATUS_CONFIG: Record<
  MonitorStatus,
  { dot: string; ring: boolean; pulse: boolean }
> = {
  up: { dot: "bg-signal-up", ring: true, pulse: true },
  down: { dot: "bg-signal-down", ring: false, pulse: false },
  pending: { dot: "bg-signal-warn", ring: false, pulse: true },
  paused: { dot: "bg-muted-foreground", ring: false, pulse: false },
};

/**
 * Indicador visual do estado REAL de um monitor.
 *
 * Importante: o estado vem de `monitor.status`, calculado no backend a
 * partir das checagens (`last_status`) e não de `is_active` — que apenas
 * indica se o monitoramento está pausado. Isso corrige a identificação de
 * monitores realmente offline (antes, um monitor pausado aparecia como
 * "fora do ar", mesmo nunca tendo falhado uma checagem).
 */
export function StatusDot({ status }: { status: MonitorStatus }) {
  const config = STATUS_CONFIG[status];
  return (
    <span
      className="relative inline-flex h-2.5 w-2.5 items-center justify-center"
      title={STATUS_LABEL[status]}
    >
      {config.ring && (
        <span className={cn("absolute inline-flex h-full w-full rounded-full animate-breathe-ring", config.dot)} />
      )}
      <span
        className={cn(
          "relative inline-flex h-2.5 w-2.5 rounded-full",
          config.dot,
          config.pulse && "animate-breathe"
        )}
      />
    </span>
  );
}

export const STATUS_LABEL: Record<MonitorStatus, string> = {
  up: "Online",
  down: "Fora do ar",
  pending: "Aguardando primeira checagem",
  paused: "Monitoramento pausado",
};
