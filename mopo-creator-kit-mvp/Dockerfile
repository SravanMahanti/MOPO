# Build stage
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .

COPY src ./src

RUN mvn clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# FFmpeg is required by the supercut pipeline (scene detection / clip assembly).
# wget is used by the healthcheck. No yt-dlp: downloading YouTube videos is a
# ToS/copyright decision for Phase 2, not something to bake into the image now.
RUN apk add --no-cache ffmpeg wget

# Create non-root user for security
RUN addgroup -g 1001 mopo && \
    adduser -u 1001 -G mopo -s /bin/sh -D mopo

# Copy the jar file
COPY --from=build /app/target/*.jar app.jar

# Uploads / local video working area (Render: attach a persistent disk here if
# supercuts are enabled; otherwise videos live on ephemeral disk).
RUN mkdir -p /app/uploads /app/data && chown -R mopo:mopo /app

# Switch to non-root user
USER mopo

# Expose port
EXPOSE 8081

# Production profile by default; override with SPRING_PROFILES_ACTIVE=dev for local runs.
ENV SPRING_PROFILES_ACTIVE=prod

# Health check — Actuator (added in Phase 0). / is a Thymeleaf page and must
# not be used as a health signal.
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8081/actuator/health || exit 1

# Database connection is configured via environment variables:
#   DATABASE_URL (or JDBC_DATABASE_URL), DATABASE_USERNAME, DATABASE_PASSWORD
# Required secrets in prod: JWT_SECRET, DATABASE_PASSWORD (see StartupSecretsValidator).
ENTRYPOINT ["java", "-jar", "app.jar"]
