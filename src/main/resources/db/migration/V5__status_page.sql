-- Página de status pública (opt-in): endereço por usuário e monitores marcados como visíveis.
ALTER TABLE users ADD COLUMN status_slug VARCHAR(64);
ALTER TABLE users ADD COLUMN status_title VARCHAR(120);
-- Único apenas entre quem ativou a página (vários NULL são permitidos).
CREATE UNIQUE INDEX ux_users_status_slug ON users (status_slug) WHERE status_slug IS NOT NULL;

ALTER TABLE monitors ADD COLUMN is_public BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX ix_monitors_public ON monitors (user_id) WHERE is_public;
