# Збірка з кореня репозиторію (потрібен contracts/openapi.yaml для генерації):
#   docker build -f backend/Dockerfile -t roomplanner-backend .
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /repo
COPY contracts ./contracts
COPY backend ./backend
WORKDIR /repo/backend
RUN ./gradlew --no-daemon bootJar -x test

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app -u 10001 app
WORKDIR /app
COPY --from=build /repo/backend/build/libs/backend-*-SNAPSHOT.jar /app/backend.jar
USER 10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/backend.jar"]
