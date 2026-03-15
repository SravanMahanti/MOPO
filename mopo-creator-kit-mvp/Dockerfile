# Build stage
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Create non-root user for security
RUN addgroup -g 1001 mopo && \
    adduser -u 1001 -G mopo -s /bin/sh -D mopo

# Copy the jar file
COPY --from=build /app/target/*.jar app.jar

# Change ownership
RUN chown -R mopo:mopo /app

# Switch to non-root user
USER mopo

# Expose port
EXPOSE 8081

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8081/ || exit 1

# Database connection is configured via environment variables:
#   DATABASE_URL, DATABASE_USERNAME, DATABASE_PASSWORD
ENTRYPOINT ["java", "-jar", "app.jar"]
