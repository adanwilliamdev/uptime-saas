-- Suporta a limpeza por retenção (delete ... where created_at < ?) sem varrer a tabela inteira.
CREATE INDEX ix_ping_logs_created_at ON ping_logs (created_at);
