# Builds the page and the backend from source; the runtime image holds only the JRE and the layered jar.
FROM node:26-alpine AS front
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# Vite writes to ../backend/src/main/resources/static, where Spring serves it from.
RUN npm run build

FROM eclipse-temurin:25-jdk AS backend
WORKDIR /build
COPY backend/mvnw backend/pom.xml ./
COPY backend/.mvn .mvn
RUN ./mvnw --batch-mode --no-transfer-progress dependency:go-offline
COPY backend/src src
COPY --from=front /build/backend/src/main/resources/static src/main/resources/static
# The tests need Docker and already run in the backend check of CI.
RUN ./mvnw --batch-mode --no-transfer-progress package -DskipTests \
 && mv target/agent-office-*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre-alpine
LABEL org.opencontainers.image.source="https://github.com/perecollet/agent-office"
WORKDIR /app
# From the least to the most often changed, so a rebuild reuses the big layers.
COPY --from=backend /build/extracted/dependencies/ ./
COPY --from=backend /build/extracted/spring-boot-loader/ ./
COPY --from=backend /build/extracted/snapshot-dependencies/ ./
COPY --from=backend /build/extracted/application/ ./
USER 10001:10001
EXPOSE 8080
# No database or key here: they come from SPRING_DATASOURCE_* and AGENT_OFFICE_API_KEY at run time.
ENTRYPOINT ["java", "-jar", "application.jar"]
