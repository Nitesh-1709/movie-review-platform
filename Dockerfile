# Two stages (SnapDeploy free tier allows 2). The React build is committed under
# backend/src/main/resources/static; rebuild it with scripts/build-web.ps1 after frontend changes.
FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /app
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=api /app/target/*.jar app.jar
ENV COOKIE_SECURE=true JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
