# SAFE SENSE: one container that serves the React app and the Spring Boot API from the same URL.
# Used by Render (or any Docker host). Local development still uses `npm run dev` + `./mvnw spring-boot:run`.

# 1) Build the React frontend
FROM node:22-slim AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2) Build the Spring Boot backend with the frontend bundled as static files
FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /app
COPY backend/pom.xml .
COPY backend/src ./src
COPY --from=web /web/dist ./src/main/resources/static
RUN mvn -B -q -DskipTests package

# 3) Small runtime image (tuned for a 512 MB instance)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=api /app/target/*.jar app.jar
ENV JAVA_OPTS="-Xmx300m -Xss512k -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
EXPOSE 8080
CMD ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar app.jar"]
