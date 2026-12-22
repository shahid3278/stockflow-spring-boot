FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -B -ntp verify

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir /app/data && chown 10001:10001 /app/data
COPY --from=build /build/target/stockflow-1.0.0.jar app.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java","-jar","app.jar","--server.address=0.0.0.0"]
