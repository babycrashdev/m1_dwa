# Stage 1: Build the application JAR
FROM docker.io/maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# Stage 2: Minimal runtime image
FROM docker.io/eclipse-temurin:17-jre-jammy
WORKDIR /app

RUN groupadd --system appuser && useradd --system --gid appuser appuser
COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p /app/logs && chown -R appuser:appuser /app

USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
