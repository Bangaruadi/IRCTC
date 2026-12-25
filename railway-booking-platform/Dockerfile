# Reusable slim runtime Dockerfile for all Spring Boot microservices
# Build JARs first on host: mvn clean package -DskipTests
FROM eclipse-temurin:21-jre-alpine

ARG MODULE_NAME
WORKDIR /app

# Install curl for container healthchecks and create a non-root user
RUN apk add --no-cache curl \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup

COPY ${MODULE_NAME}/target/${MODULE_NAME}-*.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]