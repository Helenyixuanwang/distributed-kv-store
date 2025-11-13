
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY . .

RUN mvn -q -DskipTests -pl leaderless-service -am package


FROM eclipse-temurin:17-jre
WORKDIR /app
ENV SERVER_PORT=8080
EXPOSE 8080
COPY --from=build /build/leaderless-service/target/*jar /app/app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
