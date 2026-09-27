"use client";

import { format } from "date-fns";
import { ptBR } from "date-fns/locale";
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { useMonitorHistory } from "@/hooks/useMonitors";

/**
 * Gráficos históricos de disponibilidade (uptime %) e latência média por
 * período, agregados em buckets no backend (`/monitors/{id}/history`).
 */
export function MonitorHistoryChart({
  monitorId,
  hours = 24,
}: {
  monitorId: string;
  hours?: number;
}) {
  const bucketMinutes = hours <= 24 ? 60 : hours <= 24 * 7 ? 240 : 1440;
  const { data, isLoading } = useMonitorHistory(monitorId, hours, bucketMinutes);

  const points = (data?.buckets ?? []).map((b) => ({
    time: format(new Date(b.bucket_start), hours <= 24 ? "HH:mm" : "dd/MM", { locale: ptBR }),
    uptime: b.uptime_percent,
    latency: b.avg_latency_ms,
    checks: b.total_checks,
  }));

  if (isLoading) {
    return <p className="py-6 text-center text-xs text-muted-foreground">Carregando histórico...</p>;
  }

  if (points.length === 0) {
    return (
      <p className="py-6 text-center text-xs text-muted-foreground">
        Ainda não há checagens suficientes neste período para gerar o gráfico.
      </p>
    );
  }

  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
      <div>
        <div className="mb-1 text-xs font-medium text-muted-foreground">Disponibilidade (%)</div>
        <div className="h-32 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={points}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="hsl(var(--border))" />
              <XAxis dataKey="time" tick={{ fontSize: 10 }} axisLine={false} tickLine={false} />
              <YAxis domain={[0, 100]} tick={{ fontSize: 10 }} axisLine={false} tickLine={false} width={32} />
              <Tooltip
                formatter={(value: number) => [`${value.toFixed(1)}%`, "Uptime"]}
                labelFormatter={(label) => `Período: ${label}`}
                contentStyle={{ fontSize: 12, background: "hsl(var(--panel))", border: "1px solid hsl(var(--border))" }}
              />
              <Bar dataKey="uptime" fill="hsl(var(--signal-up))" radius={[2, 2, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div>
        <div className="mb-1 text-xs font-medium text-muted-foreground">Latência média (ms)</div>
        <div className="h-32 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={points}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="hsl(var(--border))" />
              <XAxis dataKey="time" tick={{ fontSize: 10 }} axisLine={false} tickLine={false} />
              <YAxis tick={{ fontSize: 10 }} axisLine={false} tickLine={false} width={32} />
              <Tooltip
                formatter={(value: number) => [`${value.toFixed(0)}ms`, "Latência média"]}
                labelFormatter={(label) => `Período: ${label}`}
                contentStyle={{ fontSize: 12, background: "hsl(var(--panel))", border: "1px solid hsl(var(--border))" }}
              />
              <Area
                type="monotone"
                dataKey="latency"
                stroke="hsl(var(--primary))"
                fill="hsl(var(--primary) / 0.15)"
                strokeWidth={1.5}
              />
            </AreaChart>
          </ResponsiveContainer>
        </div>
      </div>
    </div>
  );
}
