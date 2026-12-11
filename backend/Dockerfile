FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline
COPY src src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd -r -u 10001 payflow
COPY --from=build /app/target/payflow-api-0.1.0-SNAPSHOT.jar app.jar
USER payflow
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
