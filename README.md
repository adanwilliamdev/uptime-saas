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
src/main/resources/db/migration/         (migrations Flyway em SQL: V1, V2, ...)

src/main/java
└── com/uptime/
    ├── UptimeApplication.java
    │
    ├── config/
    │   ├── SecurityConfig               (cadeia JWT para /api/** + login web)
    │   ├── BeansConfig                  (JWT, BCrypt, UrlGuard, LoginAttemptService)
    │   ├── UptimeProperties             (propriedades uptime.*)
    │   ├── DbUserDetailsService
    │   └── LoginAttemptListener
    │
    ├── domain/        AppUser, Monitor, PingLog, Incident
    ├── repository/    Spring Data Repositories
    ├── dto/           Contratos da API (Java Records)
    │
    ├── service/
    │   ├── CheckRecorder, MonitorCheckRunner, MonitorScheduler, DueTracker
    │   ├── SafeHttpChecker, SafeHttp, UrlGuard (checagem HTTP com proteção SSRF e DNS validado)
    │   ├── NotificationService, MonitorEvents, UptimeMetrics
    │   ├── MonitorService, UserService, TokenService
    │   ├── LoginAttemptService          (anti força bruta)
    │   └── PingLogRetention             (limpeza do histórico)
    │
    ├── api/           Controllers REST
    └── ui/            LoginView, RegisterView, DashboardView, SvgCharts
```

## ⚙️ Como executar

### Pré-requisitos

- JDK 21 ou superior
- Maven 3.9+
- Docker e Docker Compose

### 1. Iniciar o banco de dados

O `docker compose` exige as variáveis de `infra/.env` (sem valores padrão):

```bash
cp infra/.env.example infra/.env
# edite infra/.env: para desenvolvimento local use POSTGRES_PASSWORD=uptime_secret
# e preencha SECRET_KEY (openssl rand -base64 48)
docker compose -f infra/docker-compose.yml up -d db
```

### 2. Executar a aplicação

```bash
mvn spring-boot:run
```

O `pom.xml` executa este comando com o **profile `dev`** (`application-dev.properties`), que aceita
uma chave JWT e uma senha de banco de exemplo apenas para desenvolvimento local. Fora do profile
`dev`/`test` a aplicação **não inicia** sem `SECRET_KEY` e `DATABASE_PASSWORD` fortes e exclusivos.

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
export SECRET_KEY="$(openssl rand -base64 48)"
export DATABASE_PASSWORD="<senha forte do banco>"
export METRICS_PASSWORD="<senha de /metrics>"   # opcional; sem ela /metrics fica bloqueado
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
| `DATABASE_PASSWORD` | — (obrigatório) | Senha do banco; padrões/fracas são recusadas fora de dev/test |
| `SECRET_KEY` | — (obrigatório) | Chave de assinatura JWT (mínimo 32 caracteres); valores de exemplo são recusados fora de dev/test |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | `15` | Validade do access token |
| `REFRESH_TOKEN_EXPIRE_DAYS` | `30` | Validade do refresh token |
| `JWT_ISSUER` / `JWT_AUDIENCE` | `uptime-saas` / `uptime-saas-api` | Claims `iss`/`aud` emitidas e exigidas pela API |
| `METRICS_USER` / `METRICS_PASSWORD` | `prometheus` / — | HTTP Basic de `/metrics`; sem senha o endpoint fica bloqueado |
| `REGISTER_MAX_PER_IP` / `REGISTER_WINDOW_MINUTES` | `5` / `60` | Cadastros permitidos por IP na janela (`0` = sem limite) |
| `LOGIN_IP_MAX_FAILURES` / `LOGIN_IP_WINDOW_MINUTES` | `20` / `15` | Falhas de login por IP antes do bloqueio (`0` = sem limite) |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `none` | Use `native` atrás de proxy reverso confiável, para os limites usarem o IP real |
| `SCHEDULER_TICK_SECONDS` | `5` | Intervalo de execução do scheduler |
| `NOTIFY_HTTP_TIMEOUT_SECONDS` | `5` | Timeout das notificações HTTP |
| `SMTP_FROM` | `uptime-saas@localhost` | Endereço remetente |
| `SPRING_MAIL_HOST` | — | Servidor SMTP |
| `SPRING_MAIL_PORT` | — | Porta SMTP |
| `SPRING_MAIL_USERNAME` | — | Usuário SMTP |
| `SPRING_MAIL_PASSWORD` | — | Senha SMTP |
| `PORT` | `8080` | Porta HTTP da aplicação |
| `MAX_MONITORS_PER_USER` | `50` | Limite de monitores por conta (`0` = sem limite) |
| `RETENTION_DAYS` | `90` | Dias de histórico de checagens mantidos (`0` = nunca apagar) |
| `ALLOW_PRIVATE_TARGETS` | `false` | Permite monitores/webhooks para localhost e redes privadas (veja abaixo) |
| `LOGIN_MAX_FAILURES` | `5` | Falhas de login antes do bloqueio temporário |
| `LOGIN_LOCK_MINUTES` | `15` | Duração do bloqueio e da janela de contagem |

> **Segurança:** configure uma chave JWT forte e exclusiva em ambientes de produção. Nunca utilize credenciais padrão em ambientes públicos.

## 🔌 API REST

A aplicação disponibiliza endpoints REST versionados em `/api/v1`.

### Autenticação

| Método | Endpoint | Descrição |
|---|---|---|
| POST | `/api/v1/auth/register` | Cadastro de usuário |
| POST | `/api/v1/auth/login` | Autenticação; retorna `access_token`, `refresh_token` e `expires_in` |
| POST | `/api/v1/auth/refresh` | Troca um refresh token por um novo par de tokens (rotação) |
| POST | `/api/v1/auth/logout` | Revoga o refresh token informado |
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
| `/metrics` | Métricas para Prometheus (HTTP Basic; veja `METRICS_PASSWORD`) |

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
- **Status HTTP:** comparação entre o código recebido com o esperado para o monitor.

## 🛡️ Segurança

- **Segredos obrigatórios:** `SECRET_KEY` e `DATABASE_PASSWORD` não têm valor padrão. Fora dos profiles `dev` e `test`, a aplicação não inicia se estiverem ausentes, se a chave tiver menos de 32 caracteres ou se forem valores de exemplo/fracos. O `docker-compose` também exige `POSTGRES_PASSWORD` e `SECRET_KEY`. O Postgres do compose escuta apenas em `127.0.0.1`.
- **JWT:** access token curto (15 min), com `iss`, `aud` e `jti`; a API rejeita tokens sem o emissor/audiência esperados. A renovação usa **refresh tokens opacos** (256 bits, guardados só como hash SHA-256), **rotacionados a cada uso**: reapresentar um refresh token já usado revoga todas as sessões do usuário. `POST /auth/logout` revoga o token. Access tokens já emitidos não são revogáveis (são stateless) e expiram sozinhos em até `ACCESS_TOKEN_EXPIRE_MINUTES`.
- **`/metrics`:** exige HTTP Basic (`METRICS_USER`/`METRICS_PASSWORD`, credenciais independentes dos usuários do sistema); sem senha configurada o endpoint fica bloqueado. No Prometheus, use `basic_auth`. `/health` continua público.
- **Proteção SSRF:** por padrão, monitores e webhooks que apontem para `localhost`, IPs privados, link-local (ex.: `169.254.169.254`) ou CGNAT são rejeitados no cadastro e novamente a cada checagem (incluindo cada redirect, seguido manualmente, até 5 saltos). **DNS rebinding:** o cliente HTTP (OkHttp) usa um resolvedor próprio que valida os IPs no momento da conexão e conecta exatamente a eles, sem segunda resolução; proxies são ignorados e o TLS continua validando certificado e SNI pelo nome do host. Para monitorar serviços da rede interna em uma instalação própria, use `ALLOW_PRIVATE_TARGETS=true`.
- **Força bruta e abuso:** após `LOGIN_MAX_FAILURES` falhas, o e-mail fica bloqueado por `LOGIN_LOCK_MINUTES` (HTTP 429). Além disso, a API limita **por IP** os cadastros e as falhas de login. A comparação de senha é feita mesmo para e-mails inexistentes, para o tempo de resposta não revelar se a conta existe. Os contadores são em memória, por instância; atrás de proxy reverso defina `SERVER_FORWARD_HEADERS_STRATEGY=native`.
- **Limitações conhecidas:** não há verificação de e-mail no cadastro, então `register` ainda informa quando o e-mail já existe; o formulário de login da interface web é protegido apenas pelo bloqueio por e-mail (não pelo limite por IP).
- **Limites por conta:** `MAX_MONITORS_PER_USER` evita abuso de recursos.

## 🗄️ Retenção de dados

Uma rotina diária (03:17) remove checagens com mais de `RETENTION_DAYS` dias. Consultas de uptime com janela maior que a retenção refletem apenas o período mantido.
