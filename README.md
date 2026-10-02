# 🚀 Uptime SaaS

Plataforma full-stack para **monitoramento de disponibilidade de aplicações e APIs**, permitindo cadastrar endpoints HTTP, acompanhar status, latência, uptime e incidentes em tempo real.

O sistema utiliza uma arquitetura assíncrona baseada em **FastAPI, PostgreSQL, Redis e Taskiq**, com comunicação em tempo real via WebSocket.

---

## ✨ Funcionalidades

* 🔐 Autenticação com JWT
* 👤 Cadastro e gerenciamento de usuários
* 🌐 Cadastro e gerenciamento de monitores HTTP
* 📡 Verificação automática dos endpoints
* ⚡ Monitoramento assíncrono
* 📊 Histórico de verificações e latência
* 📈 Cálculo de uptime
* 🚨 Abertura e encerramento automático de incidentes
* 🔄 Atualizações de incidentes em tempo real
* 🔌 WebSocket integrado ao Redis Pub/Sub
* 🗄️ Migrations com Alembic
* 🐳 PostgreSQL e Redis via Docker Compose
* 📱 Interface responsiva com Next.js

---

## 🧩 Stack

### Backend

| Tecnologia       | Utilização           |
| ---------------- | -------------------- |
| **Python 3.12+** | Linguagem principal  |
| **FastAPI**      | API REST e WebSocket |
| **SQLAlchemy**   | ORM assíncrono       |
| **PostgreSQL**   | Banco de dados       |
| **Redis**        | Fila e Pub/Sub       |
| **Taskiq**       | Workers e scheduler  |
| **prometheus-client** | Métricas (`/metrics`) |
| **Alembic**      | Migrations           |
| **Pydantic**     | Validação de dados   |
| **JWT**          | Autenticação         |

### Frontend

| Tecnologia         | Utilização             |
| ------------------ | ---------------------- |
| **Next.js 16**     | Framework web          |
| **React 19**       | Interface              |
| **TypeScript**     | Tipagem                |
| **TanStack Query** | Gerenciamento de dados |
| **Tailwind CSS**   | Estilização            |
| **Axios**          | Comunicação com a API  |

### Infraestrutura

* Docker
* Docker Compose
* PostgreSQL
* Redis

---

## 🏗️ Arquitetura

```text
┌──────────────────────┐
│      Frontend        │
│   Next.js + React    │
└──────────┬───────────┘
           │
       REST + WS
           │
           ▼
┌──────────────────────┐
│       FastAPI        │
│       Backend        │
└──────────┬───────────┘
           │
     ┌─────┴─────┐
     │           │
     ▼           ▼
┌──────────┐  ┌──────────┐
│PostgreSQL│  │  Redis   │
│  Dados   │  │Fila/PubSub│
└──────────┘  └────┬─────┘
                   │
                   ▼
            ┌──────────────┐
            │ Taskiq Worker│
            │ + Scheduler  │
            └──────┬───────┘
                   │
                   ▼
             HTTP Monitors
```

### Fluxo de monitoramento

O scheduler verifica os monitores ativos a cada **5 segundos** (tick configurável), respeitando o intervalo de cada monitor, e coloca uma task `check_endpoint` na fila.

O worker do Taskiq:

1. Consome a task da fila.
2. Realiza a requisição HTTP.
3. Registra o resultado em `ping_logs`.
4. Identifica alterações de disponibilidade.
5. Abre ou encerra incidentes.
6. Publica o evento no Redis Pub/Sub.
7. O WebSocket `/ws/incidents` transmite a atualização para o frontend.

---

## 📁 Estrutura do projeto

```text
uptime-saas/
│
├── backend/
│   ├── app/
│   │   ├── api/v1/            # Rotas REST e WebSocket
│   │   ├── core/              # Configurações e segurança
│   │   ├── db/                # SQLAlchemy e sessões
│   │   ├── models/            # Modelos ORM
│   │   ├── schemas/           # Schemas Pydantic
│   │   ├── services/          # Regras de negócio
│   │   └── workers/           # Tasks e scheduler
│   ├── alembic/               # Migrations
│   └── requirements.txt
│
├── frontend/
│   ├── src/
│   │   ├── app/               # App Router
│   │   ├── components/ui/     # Componentes reutilizáveis
│   │   ├── hooks/             # Hooks de dados
│   │   ├── lib/               # Axios e utilitários
│   │   └── types/             # Tipos TypeScript
│   └── package.json
│
├── infra/
│   └── docker-compose.yml      # PostgreSQL + Redis
│
└── setup.ps1                   # Setup automatizado para Windows
```

---

## ⚙️ Pré-requisitos

Antes de executar o projeto, certifique-se de possuir:

* Python **3.12+**
* Node.js **20+**
* npm
* Docker Desktop
* Git

> Para utilizar o `setup.ps1`, é necessário Windows + PowerShell.

---

## 🚀 Instalação

Clone o repositório:

```bash
git clone https://github.com/adanwilliamdev/uptime-saas
cd uptime-saas
```

### 1. Infraestrutura

A partir da raiz do projeto:

```bash
cd infra
docker compose up -d
cd ..
```

Isso inicializa:

* PostgreSQL
* Redis

---

## 🐍 Backend

### macOS / Linux

```bash
cd backend

python3 -m venv .venv
source .venv/bin/activate

pip install -r requirements.txt

alembic upgrade head

uvicorn app.main:app --reload --port 8000
```

### Windows PowerShell

```powershell
cd backend

python -m venv .venv
.\.venv\Scripts\Activate.ps1

pip install -r requirements.txt

alembic upgrade head

uvicorn app.main:app --reload --port 8000
```

### Rodando os testes

```bash
cd backend
pytest -q
```

Os testes usam SQLite em memória e não dependem de PostgreSQL/Redis reais.

Caso o PowerShell bloqueie a execução do ambiente virtual:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
```

O terminal deverá apresentar `(.venv)` antes dos comandos executados.

---

## ⚙️ Worker e Scheduler

Abra um novo terminal com o ambiente virtual ativado.

### Worker

```bash
cd backend
taskiq worker app.workers.broker:broker app.workers.tasks
```

### Scheduler

Em outro terminal:

```bash
cd backend
python -m app.workers.scheduler
```

---

## 💻 Frontend

Em um novo terminal, a partir da raiz:

```bash
cd frontend

npm install
npm run dev
```

A aplicação ficará disponível em:

```text
http://localhost:3000
```

A API ficará disponível em:

```text
http://localhost:8000
```

Documentação interativa:

```text
http://localhost:8000/docs
```

Métricas (Prometheus):

```text
http://localhost:8000/metrics
```

---

## 🪟 Setup automatizado no Windows

O projeto possui um script para automatizar a configuração da infraestrutura, backend, worker, scheduler e frontend.

Execute no PowerShell:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\setup.ps1
```

---

## 🔐 Variáveis de ambiente

### Backend

Arquivo:

```text
backend/.env
```

| Variável                      | Descrição                                      |
| ----------------------------- | ---------------------------------------------- |
| `DATABASE_URL`                | Conexão assíncrona com PostgreSQL              |
| `REDIS_URL`                   | Conexão com Redis                              |
| `SECRET_KEY`                  | Chave utilizada para assinatura dos tokens JWT |
| `ALGORITHM`                   | Algoritmo utilizado pelo JWT                   |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | Tempo de expiração do token                    |

### Frontend

Arquivo:

```text
frontend/.env.local
```

| Variável              | Descrição       |
| --------------------- | --------------- |
| `NEXT_PUBLIC_API_URL` | URL base da API |

> Nunca versione credenciais, tokens ou chaves secretas no repositório.

---

## 🔌 API

### Autenticação

| Método | Endpoint                | Descrição                     |
| ------ | ----------------------- | ----------------------------- |
| `POST` | `/api/v1/auth/register` | Cria um usuário               |
| `POST` | `/api/v1/auth/login`    | Autentica e retorna JWT       |
| `GET`  | `/api/v1/auth/me`       | Retorna o usuário autenticado |

### Monitores

| Método   | Endpoint                       | Descrição                 |
| -------- | ------------------------------ | ------------------------- |
| `GET`    | `/api/v1/monitors`             | Lista os monitores        |
| `POST`   | `/api/v1/monitors`             | Cria um monitor           |
| `PATCH`  | `/api/v1/monitors/{id}`        | Atualiza um monitor       |
| `DELETE` | `/api/v1/monitors/{id}`        | Remove um monitor         |
| `GET`    | `/api/v1/monitors/{id}/logs`   | Histórico de verificações |
| `GET`    | `/api/v1/monitors/{id}/uptime` | Uptime e latência média   |
| `GET`    | `/api/v1/monitors/{id}/history` | Série histórica agregada (buckets) para gráficos |
| `GET`    | `/api/v1/monitors/{id}/incidents` | Histórico de incidentes do monitor |

### WebSocket

```text
/ws/incidents
```

Canal utilizado para receber eventos de incidentes em tempo real.

---

## 🧪 Validação

O fluxo principal da aplicação foi validado utilizando PostgreSQL e Redis reais, incluindo execução da API, worker, scheduler e build de produção do frontend.

### Fluxos validados

* ✅ Registro de usuário
* ✅ Login
* ✅ `/auth/me`
* ✅ CRUD de monitores
* ✅ Histórico de verificações
* ✅ Estatísticas de uptime
* ✅ Execução da task `check_endpoint`
* ✅ Abertura e encerramento de incidentes
* ✅ Redis Pub/Sub
* ✅ WebSocket de incidentes
* ✅ Build de produção do frontend
* ✅ Renderização do dashboard

---

## 🛠️ Correções técnicas relevantes

Durante a validação foram identificados e corrigidos problemas relacionados a:

* Migration inicial do banco de dados.
* Compatibilidade entre `passlib` e `bcrypt`.
* Conversão de `HttpUrl` para `str` antes da persistência.
* Componente `Input` do frontend.
* BOM UTF-8 em arquivos do projeto.
* Dependências vulneráveis do frontend.
* Compatibilidade do `asyncpg` com o event loop do Windows.
* Resolução de `localhost` para IPv6 no Windows.
* Conflitos de porta do PostgreSQL.
* Conexões instáveis entre Windows, Docker Desktop e WSL2.
* Ausência da página de autenticação no frontend.

---

## 📊 Status do projeto

| Área                 | Status |
| -------------------- | ------ |
| Autenticação         | ✅      |
| Monitoramento HTTP   | ✅      |
| Histórico de checks  | ✅      |
| Uptime               | ✅      |
| Incidentes           | ✅      |
| Redis Pub/Sub        | ✅      |
| WebSocket            | ✅      |
| Worker               | ✅      |
| Scheduler            | ✅      |
| PostgreSQL           | ✅      |
| Frontend             | ✅      |
| Build de produção    | ✅      |
| Testes automatizados | ✅      |
| Testes de integração | ✅      |
| Detecção real de offline | ✅  |
| Métricas / observabilidade | ✅ |
| Gráficos históricos  | ✅      |
| Notificações de incidentes | ✅ |
| Múltiplos intervalos | ✅      |

---

## 🔭 Evolução recente

* [x] Testes automatizados com `pytest` (`backend/tests/`)
* [x] Testes de integração com `httpx.AsyncClient` (`ASGITransport` contra a app real)
* [x] Identificação real de monitores offline (debounce anti-flapping via `failure_threshold`)
* [x] Métricas e observabilidade (`/metrics` no formato Prometheus + logging estruturado em JSON)
* [x] Gráficos históricos de disponibilidade e latência (`/monitors/{id}/history` + gráficos no dashboard)
* [x] Notificações de incidentes (webhook Slack/Discord-compatível e e-mail SMTP)
* [x] Suporte a múltiplos intervalos de monitoramento (scheduler por "tick" respeitando `interval_seconds` de cada monitor)

Veja a seção **"🆕 Detalhes da evolução"** abaixo para como cada item foi implementado.

## 🔭 Próximas melhorias

* [ ] Multi-tenancy / times e permissões por organização
* [ ] Status pages públicas por monitor/grupo
* [ ] Retenção e agregação automática de `ping_logs` antigos (rollup)
* [ ] Suporte a monitores TCP/ICMP além de HTTP
* [ ] Autenticação via OAuth (Google/GitHub) além de e-mail/senha

---

## 🆕 Detalhes da evolução

### ✅ Testes automatizados (`pytest` + `httpx.AsyncClient`)

* `backend/tests/conftest.py`: banco SQLite in-memory (via `aiosqlite`), com override do `get_db` e um cliente `httpx.AsyncClient` (`ASGITransport`) apontando direto para a app FastAPI — sem precisar subir um servidor.
* Um tipo de coluna `GUID` (`app/db/types.py`) foi criado para os UUIDs funcionarem tanto no PostgreSQL (produção) quanto no SQLite (testes).
* `test_security.py`: hashing de senha e JWT.
* `test_auth_api.py` / `test_monitors_api.py`: fluxos de autenticação, CRUD de monitores, isolamento entre usuários (404 ao tentar acessar monitor de outro usuário), uptime e histórico.
* `test_worker_offline_detection.py`: valida o debounce anti-flapping com `respx` mockando as chamadas HTTP do worker.
* `test_scheduler.py`: valida que cada monitor respeita seu próprio intervalo.

Rodar localmente:

```bash
cd backend
pip install -r requirements.txt
pytest -q
```

### ✅ Identificação real de monitores offline

Antes, o frontend tratava `is_active = false` (monitoramento pausado) como "fora do ar" — um bug conceitual. Agora:

* Cada monitor tem um `status` real, calculado no backend: `up`, `down`, `paused` ou `pending`.
* Uma falha isolada não abre incidente nem marca o monitor como offline: é necessário atingir `failure_threshold` falhas **consecutivas** (configurável por monitor, padrão 2) — evita falso positivo por instabilidade de rede pontual.
* A recuperação (`up`) é reportada assim que há 1 sucesso, para não atrasar a boa notícia.
* Os campos `consecutive_failures`, `consecutive_successes`, `last_status` e `last_checked_at` ficam disponíveis na API para transparência.

### ✅ Métricas e observabilidade

* `GET /metrics`: métricas no formato Prometheus (`prometheus-client`), incluindo requisições HTTP, duração de checagens, incidentes abertos/resolvidos, notificações enviadas e gauges de monitores up/down/pausados.
* Logging estruturado em JSON (`app/core/logging.py`), com middleware de observabilidade que loga método, rota, status e duração de cada requisição.
* Um background task atualiza os gauges agregados periodicamente (`METRICS_REFRESH_SECONDS`).

### ✅ Gráficos históricos de disponibilidade e latência

* Novo endpoint `GET /monitors/{id}/history?hours=24&bucket_minutes=60`: agrega os `ping_logs` em buckets de tempo, retornando uptime % e latência média/p95 por bucket.
* No frontend, cada monitor pode ser expandido (clique na linha) para ver gráficos de barras (disponibilidade) e área (latência) com `recharts`, além dos últimos incidentes.

### ✅ Notificações de incidentes

* `app/services/notification_service.py`: dispara notificações ao abrir e ao resolver um incidente.
* Dois canais opcionais, configuráveis por monitor: **webhook** (compatível com Slack/Discord) e **e-mail** (via SMTP, configurado globalmente em `backend/.env`).
* Falhas ao notificar nunca quebram a checagem do monitor (best-effort, contabilizado em métricas).

Variáveis de ambiente adicionais para e-mail (opcional):

```text
SMTP_HOST=smtp.seuservidor.com
SMTP_PORT=587
SMTP_USER=alertas@suaempresa.com
SMTP_PASSWORD=senha
SMTP_FROM=alertas@suaempresa.com
SMTP_USE_TLS=true
```

### ✅ Múltiplos intervalos de monitoramento

* Antes, o scheduler verificava **todos** os monitores ativos a cada 10 segundos fixos, ignorando o campo `interval_seconds` de cada um.
* Agora o scheduler roda em um "tick" curto e configurável (`SCHEDULER_TICK_SECONDS`, padrão 5s) e só enfileira a checagem de um monitor quando seu próprio `interval_seconds` individual já venceu — permitindo, por exemplo, um monitor crítico a cada 30s e outro menos importante a cada 30 minutos, sem duplicar processos.

---

## 📌 Observação

O indicador **"Fora do ar"** agora reflete o estado real do monitor (`status`), calculado a partir das checagens HTTP com debounce anti-flapping — e não mais `is_active`, que passou a representar exclusivamente "monitoramento pausado".

A suíte de testes automatizados (`pytest` + `httpx.AsyncClient`) cobre autenticação, CRUD de monitores, a lógica de detecção de offline/recuperação e o scheduler multi-intervalo. A validação end-to-end (PostgreSQL, Redis, API, worker, scheduler e build de produção do frontend) continua sendo feita manualmente como complemento.

---

## 📄 Licença

Este projeto está disponível para fins de estudo, portfólio e evolução técnica.

---

## 🩺 Troubleshooting: monitores presos em "Aguardando primeira checagem"

O backend roda em **3 processos separados** (API, worker e scheduler). Se só a API estiver ativa, nenhuma checagem acontece.

1. Confirme que os três terminais estão ativos. O scheduler deve imprimir `Scheduler iniciado (tick=5s)` e, a cada checagem, o worker imprime `Checagem do monitor ...`.
2. Fila do Redis: `docker exec uptime_redis redis-cli llen taskiq` (crescendo = worker parado; sempre 0 = scheduler parado).
3. Checagens gravadas: `docker exec uptime_postgres psql -U uptime -d uptime_db -c "select count(*) from ping_logs;"`
