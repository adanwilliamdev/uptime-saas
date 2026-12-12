# --- build (inclui o build de produção do frontend Vaadin) ---
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /workspace
# Camada de dependências: só é refeita quando o pom.xml muda
COPY pom.xml .
RUN mvn -B -Pproduction dependency:go-offline
COPY src ./src
RUN mvn -B -Pproduction -DskipTests clean package

# --- runtime ---
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --home-dir /app app
WORKDIR /app
COPY --from=build /workspace/target/uptime-saas-*.jar app.jar
USER app
EXPOSE 8080
# Respeita os limites de memória do container e reinicia (via restart policy) em caso de OOM
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
# /health fica na porta de gerenciamento (MANAGEMENT_PORT, padrão 8081)
HEALTHCHECK --interval=15s --timeout=5s --retries=5 --start-period=60s \
  CMD bash -c "exec 3<>/dev/tcp/127.0.0.1/\${MANAGEMENT_PORT:-8081} && printf 'GET /health HTTP/1.0\r\n\r\n' >&3 && head -n1 <&3 | grep -q ' 200'"
ENTRYPOINT ["java", "-jar", "app.jar"]
