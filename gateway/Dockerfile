FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /project
COPY . .
RUN mvn -B -ntp -pl gateway -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /project/gateway/target/gateway-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
