# Runtime image for Leaderless Spring Boot service

FROM openjdk:17.0.1-jdk-slim

# Create non-root user for security (same as A3)
RUN addgroup --gid 1000 spring \
 && adduser --uid 1000 --ingroup spring --shell /bin/sh --disabled-password --gecos "" spring

WORKDIR /app

# Copy the built jar from Maven (built outside Docker)
# 先在 leaderless-service 模块里执行：mvn -q -DskipTests package
COPY target/*.jar app.jar

# Change ownership to non-root user
RUN chown -R spring:spring /app

USER spring

# JVM memory settings for containers
ENV JAVA_OPTS="-Xmx512m -Xms256m"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
