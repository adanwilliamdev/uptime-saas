# --- build (inclui o build de produção do frontend Vaadin) ---
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /workspace
COPY pom.xml .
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
ENTRYPOINT ["java", "-jar", "app.jar"]
