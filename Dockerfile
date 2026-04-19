# =============================================================================
# Smart Transaction Categorizer - Production Dockerfile
# =============================================================================
# Pre-requisite: Build the JAR locally with JDK 25:
#   mvn clean package -DskipTests
#
# Build the image:
#   docker build -t categorizer:latest .
#
# Or use Maven:
#   mvn package -Pdocker
#
# Runtime: Amazon Corretto 25 (official Amazon OpenJDK distribution)
# =============================================================================

FROM amazoncorretto:25-alpine3.22 AS runtime

# Create non-root user for security (runs as unprivileged user)
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Create directories:
#   /app     - application home
#   /dumps   - heap dumps and thread dumps (mounted volume)
#   /logs    - GC logs directory
RUN mkdir -p /app /dumps /logs && chown -R appuser:appgroup /app /dumps /logs

WORKDIR /app

# Copy the pre-built JAR (build with: mvn clean package -DskipTests)
COPY --chown=appuser:appgroup categorizer-app/target/categorizer-app-*.jar app.jar

# Layered JAR extraction for better Docker layer caching:
# Spring Boot packages dependencies, resources, and app classes separately.
# Extracting them into distinct layers allows Docker to cache unchanged layers
# (e.g., dependencies) between builds, significantly reducing image pull/push times.
RUN java -Djarmode=layertools -jar app.jar extract --destination /app/extracted || \
    mkdir -p /app/extracted && mv app.jar /app/extracted/

USER appuser

# JVM flags for production:
# - Memory: fixed heap 512MB (tune based on workload)
# - GC: G1GC optimized for low latency (200ms max pause)
# - GC Logging: Unified logging to /logs/gc.log (rotation enabled)
# - OOM: Heap dump on OOM, then exit (allows container restart)
ENV JAVA_OPTS="\
-Xms512m \
-Xmx512m \
-XX:+UseG1GC \
-XX:MaxGCPauseMillis=200 \
-Xlog:gc*:file=/logs/gc.log:time,tags:filecount=5,filesize=10m \
-XX:+HeapDumpOnOutOfMemoryError \
-XX:HeapDumpPath=/dumps/ \
-XX:+ExitOnOutOfMemoryError \
-Djava.security.egd=file:/dev/./urandom"

ENV SPRING_PROFILES_ACTIVE=""

EXPOSE 8080

# Health check via Actuator liveness endpoint
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -q --spider http://localhost:8080/actuator/health/liveness || exit 1

# Volumes for persistent data:
#   /dumps - heap dumps, thread dumps
#   /logs  - GC logs (for offline analysis)
VOLUME ["/dumps", "/logs"]

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS $SPRING_OPTS -jar /app/extracted/app.jar"]
