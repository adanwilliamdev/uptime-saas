"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { LogOut, Plus, X } from "lucide-react";
import { useMonitors, useCreateMonitor, useDeleteMonitor } from "@/hooks/useMonitors";
import { isAuthenticated, logout } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { PulseMark } from "@/components/pulse-mark";
import { PulseStrip } from "@/components/pulse-strip";
import { MonitorRow } from "@/components/monitor-row";
import { ThemeToggle } from "@/components/theme-toggle";

export default function DashboardPage() {
  const router = useRouter();
  const [checkingAuth, setCheckingAuth] = useState(true);

  useEffect(() => {
    if (!isAuthenticated()) {
      router.replace("/login");
      return;
    }
    setCheckingAuth(false);
  }, [router]);

  const { data: monitors = [], isLoading } = useMonitors();
  const createMonitor = useCreateMonitor();
  const deleteMonitor = useDeleteMonitor();

  const [showForm, setShowForm] = useState(false);
  const [showAdvanced, setShowAdvanced] = useState(false);
  const [form, setForm] = useState({
    name: "",
    url: "",
    interval_seconds: 60,
    failure_threshold: 2,
    notify_webhook_url: "",
    notify_email: "",
  });

  const total = monitors.length;
  const down = monitors.filter((m) => m.status === "down").length;
  const active = monitors.filter((m) => m.status === "up").length;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await createMonitor.mutateAsync({
      name: form.name,
      url: form.url,
      interval_seconds: form.interval_seconds,
      failure_threshold: form.failure_threshold,
      notify_webhook_url: form.notify_webhook_url || null,
      notify_email: form.notify_email || null,
    });
    setForm({
      name: "",
      url: "",
      interval_seconds: 60,
      failure_threshold: 2,
      notify_webhook_url: "",
      notify_email: "",
    });
    setShowForm(false);
    setShowAdvanced(false);
  };

  if (checkingAuth) return null;

  return (
    <div className="min-h-screen bg-dot-grid">
      <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6">
        <header className="mb-6 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <PulseMark className="h-7 w-7" />
            <span className="font-display text-lg font-semibold tracking-tight">Uptime</span>
          </div>
          <div className="flex items-center gap-2">
            <Button onClick={() => setShowForm((v) => !v)} size="sm">
              {showForm ? <X className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
              {showForm ? "Fechar" : "Novo monitor"}
            </Button>
            <Button variant="ghost" size="sm" onClick={logout}>
              <LogOut className="h-4 w-4" />
              Sair
            </Button>
            <ThemeToggle />
          </div>
        </header>

        <div className="space-y-6">
          <PulseStrip active={active} down={down} total={total} />

          <div
            className={`surface grid overflow-hidden rounded-xl border border-border bg-panel transition-all duration-200 ${
              showForm ? "grid-rows-[1fr] opacity-100" : "grid-rows-[0fr] border-0 opacity-0"
            }`}
          >
            <div className="overflow-hidden">
              <form onSubmit={handleSubmit} className="grid grid-cols-1 gap-4 p-6 md:grid-cols-4">
                <div className="md:col-span-2">
                  <Label htmlFor="name">Nome</Label>
                  <Input
                    id="name"
                    placeholder="api-principal"
                    value={form.name}
                    onChange={(e) => setForm({ ...form, name: e.target.value })}
                    required={showForm}
                  />
                </div>
                <div className="md:col-span-2">
                  <Label htmlFor="url">URL</Label>
                  <Input
                    id="url"
                    type="url"
                    placeholder="https://api.exemplo.com/health"
                    value={form.url}
                    onChange={(e) => setForm({ ...form, url: e.target.value })}
                    required={showForm}
                  />
                </div>
                <div>
                  <Label htmlFor="interval">Intervalo (s)</Label>
                  <Input
                    id="interval"
                    type="number"
                    min={30}
                    value={form.interval_seconds}
                    onChange={(e) => setForm({ ...form, interval_seconds: Number(e.target.value) })}
                  />
                  <p className="mt-1 text-[11px] text-muted-foreground">
                    Cada monitor pode ter seu próprio intervalo (min. 30s).
                  </p>
                </div>

                <div className="md:col-span-4">
                  <button
                    type="button"
                    onClick={() => setShowAdvanced((v) => !v)}
                    className="text-xs font-medium text-muted-foreground underline underline-offset-2 hover:text-foreground"
                  >
                    {showAdvanced ? "Ocultar opções avançadas" : "Opções avançadas (sensibilidade e notificações)"}
                  </button>
                </div>

                {showAdvanced && (
                  <>
                    <div>
                      <Label htmlFor="failure_threshold">Falhas até declarar offline</Label>
                      <Input
                        id="failure_threshold"
                        type="number"
                        min={1}
                        max={10}
                        value={form.failure_threshold}
                        onChange={(e) => setForm({ ...form, failure_threshold: Number(e.target.value) })}
                      />
                      <p className="mt-1 text-[11px] text-muted-foreground">
                        Evita falso positivo por uma falha isolada (flapping).
                      </p>
                    </div>
                    <div className="md:col-span-2">
                      <Label htmlFor="notify_webhook_url">Webhook (Slack/Discord)</Label>
                      <Input
                        id="notify_webhook_url"
                        type="url"
                        placeholder="https://hooks.slack.com/..."
                        value={form.notify_webhook_url}
                        onChange={(e) => setForm({ ...form, notify_webhook_url: e.target.value })}
                      />
                    </div>
                    <div>
                      <Label htmlFor="notify_email">E-mail para alertas</Label>
                      <Input
                        id="notify_email"
                        type="email"
                        placeholder="time@empresa.com"
                        value={form.notify_email}
                        onChange={(e) => setForm({ ...form, notify_email: e.target.value })}
                      />
                    </div>
                  </>
                )}

                <div className="flex items-end md:col-span-3">
                  <Button type="submit" disabled={createMonitor.isPending}>
                    {createMonitor.isPending ? "Criando..." : "Criar monitor"}
                  </Button>
                </div>
              </form>
            </div>
          </div>

          <div className="surface rounded-xl border border-border bg-panel px-5">
            {isLoading && (
              <p className="py-8 text-center text-sm text-muted-foreground">Carregando...</p>
            )}
            {!isLoading && monitors.length === 0 && (
              <div className="flex flex-col items-center gap-3 py-14 text-center">
                <PulseMark className="h-8 w-8 opacity-60" />
                <p className="text-sm text-muted-foreground">
                  Nenhum monitor ainda. Adicione um endpoint para começar a receber pulsos.
                </p>
                <Button size="sm" onClick={() => setShowForm(true)}>
                  <Plus className="h-4 w-4" />
                  Novo monitor
                </Button>
              </div>
            )}
            {monitors.map((m) => (
              <MonitorRow
                key={m.id}
                monitor={m}
                onDelete={(id) => deleteMonitor.mutate(id)}
                isDeleting={deleteMonitor.isPending}
              />
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
