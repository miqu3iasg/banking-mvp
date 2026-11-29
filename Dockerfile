# Multi-stage Dockerfile for banking-mvp (Spring Boot 4 / Java 21)
#
# Stage 1: build the application with Maven (tests are executed in CI,
# not during image build).
# Stage 2: run the application with a JRE only, using the production profile.

# ---------------- Build stage ----------------
FROM eclipse-temurin:21-jdk AS builder

WORKDIR /workspace

# Cache maven dependencies separately for faster rebuilds.
COPY mvnw .
COPY .mvn .mvn
COPY pom.xml .
RUN ./mvnw dependency:go-offline -q

# Copy sources and build the fat jar (skip tests; they run in CI).
COPY src src
RUN ./mvnw package -DskipTests -q

# Locate the built application jar.
ARG JAR_FILE=target/*.jar

# ---------------- Run stage ----------------
FROM eclipse-temurin:21-jre AS runner

WORKDIR /app

# Non-root user for production execution.
RUN groupadd -r banking && useradd -r -g banking banking

# Copy the fat jar from the build stage.
COPY --from=builder /workspace/target/*.jar app.jar

# Production configuration: default to prod profile.
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms512m -Xmx512m"

USER banking

EXPOSE 8085

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dspring.profiles.active=$SPRING_PROFILES_ACTIVE -jar app.jar"]
