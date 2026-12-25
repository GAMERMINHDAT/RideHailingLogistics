# =============================================================================
# MULTI-STAGE BUILD: Build stage + Runtime stage
# =============================================================================

# ---- BUILD STAGE ----
FROM eclipse-temurin:17-jdk-alpine AS builder

# Install maven
RUN apk add --no-cache maven

WORKDIR /app

# Copy maven wrapper and pom first (for dependency caching)
COPY mvnw pom.xml ./
COPY .mvn .mvn

# Download dependencies (cached layer)
RUN ./mvnw dependency:go-offline -B

# Copy source code
COPY src src

# Build application
RUN ./mvnw clean package -DskipTests -B

# ---- RUNTIME STAGE ----
FROM eclipse-temurin:17-jre-alpine

# Install curl for healthcheck, tzdata for timezone
RUN apk add --no-cache curl tzdata

# Create non-root user
RUN addgroup -g 1000 -S ridehailing && \
    adduser -u 1000 -S ridehailing -G ridehailing

WORKDIR /app

# Copy built jar from builder
COPY --from=builder /app/target/*.jar app.jar

# Change ownership to non-root user
RUN chown -R ridehailing:ridehailing /app

# Switch to non-root user
USER ridehailing

# Expose port
EXPOSE 8080

# JVM options for container environment
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -Djava.security.egd=file:/dev/./urandom -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Ho_Chi_Minh"

# Healthcheck
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD curl -f http://localhost:8080/actuator/health || exit 1

# Run application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]