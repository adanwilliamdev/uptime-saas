from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    DATABASE_URL: str
    REDIS_URL: str
    SECRET_KEY: str
    ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 60

    # --- Scheduler ---
    # Granularidade (segundos) com que o scheduler verifica quais monitores
    # já venceram seu intervalo individual. Cada monitor ainda respeita seu
    # próprio `interval_seconds` (suporte a múltiplos intervalos).
    SCHEDULER_TICK_SECONDS: int = 5

    # --- Observabilidade ---
    LOG_LEVEL: str = "INFO"
    LOG_JSON: bool = True
    METRICS_REFRESH_SECONDS: int = 15

    # --- Notificações de incidentes ---
    NOTIFY_HTTP_TIMEOUT_SECONDS: float = 5.0

    SMTP_HOST: str | None = None
    SMTP_PORT: int = 587
    SMTP_USER: str | None = None
    SMTP_PASSWORD: str | None = None
    SMTP_FROM: str | None = None
    SMTP_USE_TLS: bool = True


settings = Settings()
