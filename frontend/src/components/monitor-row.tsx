"use client";

import { useState } from "react";
import { format } from "date-fns";
import { ptBR } from "date-fns/locale";
import { ChevronDown, Clock, Trash2 } from "lucide-react";
import { Line, LineChart, ResponsiveContainer, YAxis } from "recharts";
import { useMonitorIncidents, useMonitorLogs, useMonitorUptime } from "@/hooks/useMonitors";
import { StatusDot, STATUS_LABEL } from "@/components/status-dot";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { MonitorHistoryChart } from "@/components/monitor-history-chart";
import { cn } from "@/lib/utils";
import type { Monitor } from "@/types";

export function MonitorRow({
  monitor,
  onDelete,
  isDeleting,
}: {
  monitor: Monitor;
  onDelete: (id: string) => void;
  isDeleting: boolean;
}) {
  const [confirming, setConfirming] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const { data: logs = [] } = useMonitorLogs(monitor.id, 24);
  const { data: uptime } = useMonitorUptime(monitor.id, 7);
  const { data: incidents = [] } = useMonitorIncidents(monitor.id, 5, { enabled: expanded });

  const sparkData = logs
    .slice()
    .reverse()
    .map((log, i) => ({ i, ms: log.response_time_ms, up: log.is_up }));

  // Estado REAL do monitor (calculado no backend a partir das checagens),
  // não mais confundido com `is_active` (que só indica pausa/ativação).
  const lineColor =
    monitor.status === "down" ? "hsl(var(--signal-down))" : "hsl(var(--signal-up))";

  const badgeVariant =
    monitor.status === "up" ? "up" : monitor.status === "down" ? "down" : monitor.status === "pending" ? "warn" : "default";

  return (
    <div className="border-b border-border last:border-b-0">
      <div className="group flex items-center gap-4 px-1 py-4">
        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          className="flex min-w-0 flex-1 items-center gap-4 text-left"
          aria-expanded={expanded}
        >
          <StatusDot status={monitor.status} />

          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-2 truncate font-display text-[15px] font-medium">
              {monitor.name}
              {monitor.consecutive_failures > 0 && monitor.status !== "down" && (
                <span className="text-xs font-normal text-signal-warn">
                  ({monitor.consecutive_failures}/{monitor.failure_threshold} falhas)
                </span>
              )}
            </div>
            <div className="truncate font-data text-xs text-muted-foreground">{monitor.url}</div>
          </div>

          <Badge variant={badgeVariant}>{STATUS_LABEL[monitor.status]}</Badge>
        </button>

        <div className="hidden h-9 w-28 shrink-0 sm:block">
          {sparkData.length > 1 ? (
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={sparkData}>
                <YAxis hide domain={["dataMin - 10", "dataMax + 10"]} />
                <Line
                  type="monotone"
                  dataKey="ms"
                  stroke={lineColor}
                  strokeWidth={1.5}
                  dot={false}
                  isAnimationActive={false}
                />
              </LineChart>
            </ResponsiveContainer>
          ) : (
            <div className="h-px w-full self-center bg-border" />
          )}
        </div>

        <div className="hidden shrink-0 items-center gap-1 text-xs text-muted-foreground md:flex">
          <Clock className="h-3 w-3" />
          <span className="font-data">{monitor.interval_seconds}s</span>
        </div>

        <div className="w-16 shrink-0 text-right font-data text-sm">
          {uptime ? `${uptime.avg_latency_ms.toFixed(0)}ms` : "—"}
        </div>

        <div className="w-16 shrink-0 text-right font-data text-sm">
          {uptime ? `${uptime.uptime_percent.toFixed(1)}%` : "—"}
        </div>

        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          className="shrink-0 rounded p-1 text-muted-foreground hover:bg-panel-hover"
          aria-label={expanded ? "Recolher detalhes" : "Expandir detalhes"}
        >
          <ChevronDown className={cn("h-4 w-4 transition-transform", expanded && "rotate-180")} />
        </button>

        <div className="shrink-0">
          {confirming ? (
            <div className="flex items-center gap-1.5">
              <Button
                variant="destructive"
                size="sm"
                onClick={() => onDelete(monitor.id)}
                disabled={isDeleting}
              >
                {isDeleting ? "Removendo..." : "Confirmar"}
              </Button>
              <Button variant="ghost" size="sm" onClick={() => setConfirming(false)}>
                Cancelar
              </Button>
            </div>
          ) : (
            <Button
              variant="ghost"
              size="icon"
              className="opacity-0 transition-opacity group-hover:opacity-100 focus-visible:opacity-100"
              onClick={() => setConfirming(true)}
              aria-label={`Remover ${monitor.name}`}
            >
              <Trash2 className="h-4 w-4" />
            </Button>
          )}
        </div>
      </div>

      {expanded && (
        <div className="space-y-4 border-t border-dashed border-border px-1 pb-5 pt-4">
          <MonitorHistoryChart monitorId={monitor.id} hours={24} />

          <div>
            <div className="mb-2 text-xs font-medium text-muted-foreground">Últimos incidentes</div>
            {incidents.length === 0 ? (
              <p className="text-xs text-muted-foreground">Nenhum incidente registrado.</p>
            ) : (
              <ul className="space-y-1.5">
                {incidents.map((inc) => (
                  <li key={inc.id} className="flex items-center justify-between text-xs">
                    <span className="text-muted-foreground">
                      {format(new Date(inc.started_at), "dd/MM HH:mm", { locale: ptBR })}
                      {inc.resolved_at
                        ? ` → ${format(new Date(inc.resolved_at), "dd/MM HH:mm", { locale: ptBR })}`
                        : " → em aberto"}
                    </span>
                    <span className="truncate font-data text-muted-foreground/80">{inc.cause}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
