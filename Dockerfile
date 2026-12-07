# --- build (inclui o build de produção do frontend Vaadin) ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -Pproduction -DskipTests clean package

# --- runtime ---
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/uptime-saas-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
