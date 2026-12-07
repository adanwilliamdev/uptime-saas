# 🚀 Uptime SaaS (100% Java)

Plataforma para **monitoramento de disponibilidade de aplicações e APIs**: cadastre endpoints HTTP, acompanhe status, latência, uptime e incidentes em tempo real.

Backend **e** frontend escritos inteiramente em Java, sem Python, Node/TypeScript escritos à mão, Redis ou filas externas.

---

## ✨ Funcionalidades

* 🔐 Cadastro, login (formulário na interface) e **JWT** para a API REST
* 🌐 CRUD de monitores HTTP, cada um com seu próprio intervalo (mín. 30s), timeout e status esperado
* 📡 Verificação automática com threads virtuais (Java 21)
* 🧠 Detecção real de queda com **anti-flapping** (`failure_threshold` falhas consecutivas)
* 🚨 Abertura e resolução automática de incidentes
* 🔔 Alertas por **webhook** (Slack/Discord) e **e-mail** (SMTP opcional)
* 📊 Histórico agregado, uptime, latência média e p95 (gráficos SVG gerados em Java)
* ⚡ Atualização em **tempo real** na interface via Vaadin Push
* 📈 Métricas Prometheus em `/metrics` e health check em `/health`
* 🗄️ Migrations Flyway (escritas em Java) sobre PostgreSQL

## 🧩 Stack

| Camada | Tecnologia |
| --- | --- |
| Linguagem | **Java 21** |
| Backend | **Spring Boot 3.3** (Web, Security, Data JPA, Validation, Actuator, Mail) |
| Frontend | **Vaadin Flow 24** (UI 100% em Java) |
| Autenticação | Spring Security: sessão para a UI, **JWT (HS256)** para `/api/**` |
| Banco | **PostgreSQL** (H2 nos testes) + **Flyway** |
| Agendamento | `@Scheduled` + threads virtuais |
| Tempo real | `MonitorEvents` (eventos em memória) + Vaadin `@Push` |
| Observabilidade | Micrometer + Prometheus |
| Testes | JUnit 5, MockMvc, Mockito |

### Mapa da conversão

| Antes | Agora |
| --- | --- |
| FastAPI + Pydantic | Spring Web + Bean Validation (records) |
| SQLAlchemy + Alembic | Spring Data JPA + Flyway (`db.migration.V1__Initial_schema`) |
| python-jose / passlib | Spring Security OAuth2 Resource Server (Nimbus) / BCrypt |
| Taskiq + Redis (fila) | `MonitorScheduler` + `MonitorCheckRunner` (threads virtuais) |
| Redis Pub/Sub + WebSocket | `MonitorEvents` + Vaadin Push |
| prometheus-client | Micrometer (`/metrics`) |
| Next.js, React, Tailwind, Recharts | Vaadin Flow + gráficos SVG em `SvgCharts` |
| pytest + respx | JUnit 5 + Mockito |

## 🏗️ Estrutura

```text
src/main/java
├── db/migration/V1__Initial_schema.java   # esquema do banco (Flyway em Java)
└── com/uptime
    ├── UptimeApplication.java
    ├── config/      # segurança (UI + API), JWT, propriedades
    ├── domain/      # entidades JPA: AppUser, Monitor, PingLog, Incident
    ├── repository/  # Spring Data
    ├── dto/         # contratos da API REST (records)
    ├── service/     # regras: CheckRecorder, MonitorCheckRunner, MonitorScheduler, notificações...
    ├── api/         # controllers REST /api/v1
    └── ui/          # telas Vaadin: Login, Registro, Dashboard, SvgCharts
```

## ▶️ Como executar

**Requisitos:** JDK 21+, Maven 3.9+ e Docker (para o PostgreSQL).

```bash
# 1) Banco de dados
docker compose -f infra/docker-compose.yml up -d db

# 2) Aplicação (modo desenvolvimento)
mvn spring-boot:run
```

Abra <http://localhost:8080>, crie uma conta e cadastre seu primeiro monitor.

> O plugin do Vaadin baixa e gerencia sozinho as ferramentas internas de build do frontend na primeira execução (pode levar alguns minutos). Você não escreve nenhum arquivo JS/TS.

### Produção

```bash
mvn -Pproduction clean package
java -jar target/uptime-saas-2.0.0.jar
```

Ou tudo em contêiner: `docker compose -f infra/docker-compose.yml --profile app up --build`.

### Testes

```bash
mvn test
```

## ⚙️ Configuração (variáveis de ambiente)

| Variável | Padrão | Descrição |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://127.0.0.1:5433/uptime_db` | URL JDBC |
| `DATABASE_USER` / `DATABASE_PASSWORD` | `uptime` / `uptime_secret` | Credenciais |
| `SECRET_KEY` | (valor de desenvolvimento) | Chave do JWT, **mín. 32 caracteres. Troque em produção** |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | `60` | Validade do token |
| `SCHEDULER_TICK_SECONDS` | `5` | Granularidade com que o scheduler verifica monitores vencidos |
| `NOTIFY_HTTP_TIMEOUT_SECONDS` | `5` | Timeout dos webhooks |
| `SMTP_FROM` | `uptime-saas@localhost` | Remetente dos alertas |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | — | SMTP (sem host, o e-mail é ignorado) |
| `PORT` | `8080` | Porta HTTP |

## 🔌 API REST

Autenticação: `POST /api/v1/auth/login` retorna `access_token`; envie `Authorization: Bearer <token>`.

| Método | Rota | Descrição |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | Criar conta |
| POST | `/api/v1/auth/login` | Obter token |
| GET | `/api/v1/auth/me` | Usuário atual |
| GET/POST | `/api/v1/monitors` | Listar / criar monitores |
| PATCH/DELETE | `/api/v1/monitors/{id}` | Atualizar (parcial) / remover |
| GET | `/api/v1/monitors/{id}/logs?hours=24&limit=500` | Checagens recentes |
| GET | `/api/v1/monitors/{id}/uptime?days=7` | Uptime e latência média |
| GET | `/api/v1/monitors/{id}/history?hours=24&bucket_minutes=60` | Série agregada (gráficos) |
| GET | `/api/v1/monitors/{id}/incidents?limit=50` | Incidentes |
| GET | `/health`, `/metrics` | Saúde e métricas Prometheus |

Erros seguem o formato `{"detail": "..."}`. No `PATCH`, campos ausentes são ignorados; envie `""` em `notify_webhook_url`/`notify_email` para removê-los.

## 🧠 Como funciona a detecção de queda

1. O scheduler roda a cada tick e dispara os monitores cujo intervalo individual venceu.
2. A checagem HTTP é feita fora de transação; o resultado é gravado em `CheckRecorder` (transacional).
3. O monitor só vira **down** após `failure_threshold` falhas seguidas (abre incidente + alerta); volta a **up** no primeiro sucesso (resolve incidente + alerta).
4. Eventos são publicados e as telas abertas atualizam em tempo real.
