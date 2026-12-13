-- Agendamento no banco (vários workers/instâncias sem duplicar checagens):
-- um monitor é "reivindicado" com SELECT ... FOR UPDATE SKIP LOCKED e next_check_at é avançado.
ALTER TABLE monitors ADD COLUMN next_check_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX ix_monitors_due ON monitors (next_check_at) WHERE is_active;

-- Checagens configuráveis: método HTTP e palavra-chave esperada no corpo.
ALTER TABLE monitors ADD COLUMN http_method VARCHAR(10) NOT NULL DEFAULT 'GET';
ALTER TABLE monitors ADD COLUMN expected_keyword VARCHAR(200);

-- Retry de notificações: "notified" = alerta de abertura entregue;
-- "resolved_notified" = alerta de resolução entregue.
ALTER TABLE incidents ADD COLUMN resolved_notified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE incidents ADD COLUMN notify_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE incidents ADD COLUMN last_notify_attempt_at TIMESTAMP WITH TIME ZONE;
-- incidentes anteriores a esta migration não devem disparar reenvio
UPDATE incidents SET notified = TRUE;
CREATE INDEX ix_incidents_pending ON incidents (started_at) WHERE notified = FALSE;
