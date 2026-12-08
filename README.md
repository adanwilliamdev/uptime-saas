# 🚀 Uptime SaaS

Plataforma SaaS para **monitoramento de disponibilidade de aplicações e APIs HTTP**, permitindo cadastrar endpoints, acompanhar status, latência, uptime e incidentes em tempo real.

Desenvolvida integralmente em **Java 21**, incluindo backend e frontend, com foco em monitoramento automatizado, detecção inteligente de falhas, segurança e observabilidade.

## ✨ Funcionalidades

- 🔐 **Autenticação e segurança:** cadastro de usuários, login e autenticação JWT.
- 🌐 **Gerenciamento de monitores:** CRUD de endpoints HTTP com configurações individuais de intervalo, timeout e status esperado.
- 📡 **Monitoramento automatizado:** verificações periódicas utilizando threads virtuais do Java 21.
- 🧠 **Detecção inteligente de falhas:** mecanismo anti-flapping com limite configurável de falhas consecutivas (`failure_threshold`).
- 🚨 **Gerenciamento de incidentes:** abertura e resolução automática de incidentes.
- 🔔 **Sistema de notificações:** alertas por webhook (Slack/Discord) e e-mail via SMTP.
- 📊 **Histórico e indicadores:** uptime, latência média, percentil p95 e histórico de verificações.
- ⚡ **Atualização em tempo real:** sincronização automática do dashboard utilizando Vaadin Push.
- 📈 **Observabilidade:** métricas Prometheus em `/metrics` e verificação de saúde em `/health`.
- 🗄️ **Persistência e versionamento:** PostgreSQL com migrations gerenciadas pelo Flyway.

## 🧩 Stack Tecnológica

| Camada | Tecnologia |
|---|---|
| Linguagem | **Java 21** |
| Backend | Spring Boot 3.3 |
| Interface Web | Vaadin Flow 24 |
| API REST | Spring Web |
| Segurança | Spring Security, JWT (HS256), BCrypt |
| Persistência | Spring Data JPA, Hibernate |
| Banco de Dados | PostgreSQL |
| Migrations | Flyway |
| Validação | Jakarta Bean Validation |
| Agendamento | Spring Scheduler (`@Scheduled`) |
| Concorrência | Java Virtual Threads |
| Comunicação em tempo real | Vaadin Push |
| Gráficos | SVG gerado em Java |
| Monitoramento | Micrometer, Prometheus |
| E-mail | Spring Mail / SMTP |
| Testes | JUnit 5, Mockito, MockMvc |
| Infraestrutura | Docker, Docker Compose |
| Build | Maven |

## 🏗️ Arquitetura do Projeto

```text
src/main/java
├── db/migration/
│   └── V1__Initial_schema.java
│
└── com/uptime/
    ├── UptimeApplication.java
    │
    ├── config/
    │   ├── SecurityConfig
    │   ├── JwtConfig
    │   └── ApplicationProperties
    │
    ├── domain/
    │   ├── AppUser
    │   ├── Monitor
    │   ├── PingLog
    │   └── Incident
    │
    ├── repository/
    │   └── Spring Data Repositories
    │
    ├── dto/
    │   └── API Contracts (Java Records)
    │
    ├── service/
    │   ├── CheckRecorder
    │   ├── MonitorCheckRunner
    │   ├── MonitorScheduler
    │   └── Notification Services
    │
    ├── api/
    │   └── REST Controllers
    │
    └── ui/
        ├── LoginView
        ├── RegisterView
        ├── DashboardView
        └── SvgCharts
```

## ⚙️ Como executar

### Pré-requisitos

- JDK 21 ou superior
- Maven 3.9+
- Docker e Docker Compose

### 1. Iniciar o banco de dados

```bash
docker compose -f infra/docker-compose.yml up -d db
```

### 2. Executar a aplicação

```bash
mvn spring-boot:run
```

### 3. Acessar o sistema

Abra no navegador:

**http://localhost:8080**

Crie sua conta e cadastre o primeiro endpoint para iniciar o monitoramento.

### Build de produção

```bash
mvn -Pproduction clean package
```

Executar o JAR:

```bash
java -jar target/uptime-saas-2.0.0.jar
```

### Executar com Docker

```bash
docker compose -f infra/docker-compose.yml --profile app up --build
```

### Executar testes

```bash
mvn test
```

## 🔧 Configuração

A aplicação utiliza variáveis de ambiente para configuração:

| Variável | Padrão | Descrição |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://127.0.0.1:5433/uptime_db` | URL de conexão JDBC |
| `DATABASE_USER` | `uptime` | Usuário do banco |
| `DATABASE_PASSWORD` | `uptime_secret` | Senha do banco |
| `SECRET_KEY` | Valor de desenvolvimento | Chave de assinatura JWT (mínimo 32 caracteres) |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | `60` | Validade do token |
| `SCHEDULER_TICK_SECONDS` | `5` | Intervalo de execução do scheduler |
| `NOTIFY_HTTP_TIMEOUT_SECONDS` | `5` | Timeout das notificações HTTP |
| `SMTP_FROM` | `uptime-saas@localhost` | Endereço remetente |
| `SPRING_MAIL_HOST` | — | Servidor SMTP |
| `SPRING_MAIL_PORT` | — | Porta SMTP |
| `SPRING_MAIL_USERNAME` | — | Usuário SMTP |
| `SPRING_MAIL_PASSWORD` | — | Senha SMTP |
| `PORT` | `8080` | Porta HTTP da aplicação |
| `ALLOW_PRIVATE_TARGETS` | `false` | Permite monitores/webhooks em localhost e redes privadas (desliga a proteção SSRF) |
| `MAX_LOGIN_FAILURES` | `5` | Falhas de login por e-mail antes de bloquear temporariamente (HTTP 429) |
| `LOGIN_FAILURE_WINDOW_MINUTES` | `15` | Janela de contagem/bloqueio das falhas de login |
| `MAX_MONITORS_PER_USER` | `50` | Máximo de monitores por conta (`0` = ilimitado) |
| `PING_LOG_RETENTION_DAYS` | `90` | Dias de retenção dos logs de ping (`0` = manter para sempre) |

> **Segurança:** configure uma chave JWT forte e exclusiva em ambientes de produção. Nunca utilize credenciais padrão em ambientes públicos.

## 🔌 API REST

A aplicação disponibiliza endpoints REST versionados em `/api/v1`.

### Autenticação

| Método | Endpoint | Descrição |
|---|---|---|
| POST | `/api/v1/auth/register` | Cadastro de usuário |
| POST | `/api/v1/auth/login` | Autenticação e geração de token |
| GET | `/api/v1/auth/me` | Consultar usuário autenticado |

### Monitores

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/v1/monitors` | Listar monitores |
| POST | `/api/v1/monitors` | Criar monitor |
| PATCH | `/api/v1/monitors/{id}` | Atualizar configurações |
| DELETE | `/api/v1/monitors/{id}` | Remover monitor |

### Histórico e incidentes

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/v1/monitors/{id}/logs` | Consultar verificações recentes |
| GET | `/api/v1/monitors/{id}/uptime` | Consultar disponibilidade e latência |
| GET | `/api/v1/monitors/{id}/history` | Consultar histórico agregado |
| GET | `/api/v1/monitors/{id}/incidents` | Consultar incidentes |

### Observabilidade

| Endpoint | Descrição |
|---|---|
| `/health` | Verificação de saúde da aplicação |
| `/metrics` | Métricas para Prometheus |

**Autenticação da API:**

O login retorna um `access_token`, utilizado nas requisições protegidas:

```http
Authorization: Bearer <access_token>
```

## 🧠 Detecção e gerenciamento de incidentes

O mecanismo de monitoramento utiliza verificações automatizadas e um sistema de tolerância a falhas para evitar notificações causadas por instabilidades momentâneas.

**Fluxo de monitoramento:**

1. O scheduler identifica os monitores cujo intervalo individual de execução venceu.
2. O `MonitorCheckRunner` executa a requisição HTTP utilizando threads virtuais.
3. O resultado da verificação é persistido pelo `CheckRecorder`, dentro de uma transação.
4. O monitor é considerado indisponível somente após atingir o limite configurado de falhas consecutivas (`failure_threshold`).
5. Ao confirmar uma queda, o sistema abre automaticamente um incidente e dispara as notificações configuradas.
6. Quando uma nova verificação retorna sucesso, o monitor volta ao estado operacional e o incidente é resolvido automaticamente.
7. Os eventos são publicados para atualizar os dashboards conectados em tempo real.

## 📊 Indicadores de monitoramento

O sistema acompanha indicadores importantes para análise de disponibilidade e desempenho:

- **Uptime:** percentual de disponibilidade de cada endpoint.
- **Latência média:** tempo médio de resposta das verificações.
- **P95:** percentil 95 da latência.
- **Status HTTP:** comparação entre o código recebido
