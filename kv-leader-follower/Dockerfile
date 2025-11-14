# Use Eclipse Temurin Debian-based image (larger but more compatible)
FROM eclipse-temurin:17-jre

# Set working directory
WORKDIR /app

# Copy the JAR file
COPY target/kv-leader-follower-1.0.0.jar app.jar

# Expose port
EXPOSE 8080

# Install curl for health check
RUN apt-get update && \
    apt-get install -y curl && \
    apt-get clean && \
    rm -rf /var/lib/apt/lists/*

# Health check
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:8080/v1/health || exit 1

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]