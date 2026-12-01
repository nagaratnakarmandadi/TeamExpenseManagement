# ==============================================================================
# Stage 1: Build React + Vite Frontend Assets
# ==============================================================================
FROM node:20-alpine AS frontend-builder
WORKDIR /build

COPY frontend/package.json frontend/package-lock.json ./frontend/
RUN cd frontend && npm ci

COPY frontend/ ./frontend/
# Vite outputs bundled assets to ../src/main/resources/static
RUN mkdir -p src/main/resources/static && cd frontend && npm run build

# ==============================================================================
# Stage 2: Build Spring Boot Backend Executable JAR
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS backend-builder
WORKDIR /build

COPY pom.xml ./
# Pre-fetch dependencies for faster incremental builds
RUN mvn -B dependency:go-offline

COPY src/ ./src/
COPY --from=frontend-builder /build/src/main/resources/static/ ./src/main/resources/static/

RUN mvn -B -DskipTests clean package

# ==============================================================================
# Stage 3: Minimal Production Runtime Image
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Create non-root user and persistent upload storage directory
RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && mkdir -p /app/uploads/receipts \
    && chown -R appuser:appgroup /app

COPY --from=backend-builder --chown=appuser:appgroup /build/target/*.jar app.jar

USER appuser

EXPOSE 9191

ENV SPRING_PROFILES_ACTIVE=prod
ENV APP_UPLOAD_DIR=/app/uploads/receipts
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:9191/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
