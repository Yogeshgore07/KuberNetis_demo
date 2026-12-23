FROM eclipse-temurin:21-jdk-alpine

WORKDIR /app

COPY lib/ojdbc14.jar /app/lib/ojdbc14.jar
COPY AppServer.java /app/AppServer.java

RUN javac -cp /app/lib/ojdbc14.jar AppServer.java

EXPOSE 8081

CMD ["java", "-cp", ".:/app/lib/ojdbc14.jar", "AppServer"]
