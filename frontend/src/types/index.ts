export interface User {
  id: string;
  email: string;
  created_at: string;
}

export type MonitorStatus = "up" | "down" | "paused" | "pending";

export interface Monitor {
  id: string;
  user_id: string;
  name: string;
  url: string;
  interval_seconds: number;
  timeout_seconds: number;
  expected_status_code: number;
  is_active: boolean;
  created_at: string;
  // Detecção real de disponibilidade (distinta de is_active, que só indica
  // se o monitoramento está pausado ou não).
  failure_threshold: number;
  consecutive_failures: number;
  consecutive_successes: number;
  last_status: boolean | null;
  last_checked_at: string | null;
  status: MonitorStatus;
  notify_webhook_url?: string | null;
  notify_email?: string | null;
}

export interface MonitorCreate {
  name: string;
  url: string;
  interval_seconds?: number;
  timeout_seconds?: number;
  expected_status_code?: number;
  is_active?: boolean;
  failure_threshold?: number;
  notify_webhook_url?: string | null;
  notify_email?: string | null;
}

export interface PingLog {
  id: number;
  monitor_id: string;
  status_code: number | null;
  response_time_ms: number;
  is_up: boolean;
  error_message: string | null;
  created_at: string;
}

export interface UptimeStats {
  monitor_id: string;
  window_days: number;
  total_checks: number;
  successful_checks: number;
  uptime_percent: number;
  avg_latency_ms: number;
}

export interface HistoryBucket {
  bucket_start: string;
  total_checks: number;
  up_checks: number;
  uptime_percent: number;
  avg_latency_ms: number;
  p95_latency_ms: number;
}

export interface MonitorHistory {
  monitor_id: string;
  bucket_minutes: number;
  window_hours: number;
  buckets: HistoryBucket[];
}

export interface Incident {
  id: string;
  monitor_id: string;
  started_at: string;
  resolved_at: string | null;
  cause: string | null;
}
