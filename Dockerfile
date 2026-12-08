FROM eclipse-temurin:17-jre-alpine
COPY build/libs/*.jar app.jar
ENTRYPOINT ["java","-jar","/app.jar"]
Then scroll down and tap "Commit changes."
