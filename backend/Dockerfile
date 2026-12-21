# Build (the Maven cache mount makes rebuilds reuse downloaded dependencies)
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# Retries help on slow or patchy connections; downloads stay in the cache mount for the next build.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
      -Daether.connector.http.retryHandler.count=5 -Daether.connector.requestTimeout=120000 \
    && cp target/*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --destination extracted

# Run as a non-root user
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S app && adduser -S app -G app && mkdir -p /data/uploads && chown -R app:app /data
WORKDIR /app
# Unpacked jar: classes load faster than from the nested jar
COPY --from=build /src/extracted/ ./
USER app
ENV STORAGE_LOCAL_DIR=/data/uploads \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness | grep -q UP || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
