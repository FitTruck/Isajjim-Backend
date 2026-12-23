FROM eclipse-temurin:17-jre
# 사진을 비교하는 OpenCV 라이브러리가 GTK 2를 요구한다.
RUN apt-get update \
    && apt-get install -y --no-install-recommends libgtk2.0-0t64 \
    && rm -rf /var/lib/apt/lists/*
ENV TZ=Asia/Seoul
# 지나치게 큰 사진은 메모리에 펼치기 전에 거부한다. Photo.MAX_PIXELS와 같은 값이다.
ENV OPENCV_IO_MAX_IMAGE_PIXELS=25000000
# 사진 처리용 메모리가 스레드마다 따로 쌓이는 것을 막는다. 사진 120장 부하에서 최대 사용량이 1.4GB에서 1.0GB로 줄었다.
ENV MALLOC_ARENA_MAX=2
WORKDIR /
COPY build/libs/isajjim.jar /app.jar
USER 10001:10001
# 홈 디렉터리가 없는 사용자이므로 네이티브 라이브러리를 풀 위치를 정한다.
ENTRYPOINT ["java", "-Dorg.bytedeco.javacpp.cachedir=/tmp/javacpp", "-jar", "/app.jar"]
