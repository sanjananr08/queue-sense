# ---- build stage: Maven compiles the Java and bundles one runnable jar
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- run stage: small Java runtime only
FROM eclipse-temurin:17-jre
ENV QS_DB=/data/queuesense.db PORT=8080 COOKIE_SECURE=1
WORKDIR /app
COPY --from=build /src/target/queuesense.jar /app/queuesense.jar
RUN mkdir -p /data && useradd -m qs && chown -R qs /data /app
USER qs
VOLUME /data
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/queuesense.jar"]
