FROM eclipse-temurin:17-jre
ENV TZ=Asia/Seoul
WORKDIR /
COPY build/libs/isajjim.jar /app.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app.jar"]
