FROM eclipse-temurin:17-jdk

RUN apt-get update && \
    apt-get install -y ghostscript && \
    apt-get clean
ARG JAR_FILE=build/libs/*.jar
COPY ${JAR_FILE} app.jar

# 메모리 512MB 서버(t3.nano)용 JVM 설정
# - SerialGC: GC 스레드·자료구조가 가장 작음
# - TieredStopAtLevel=1: 가벼운 C1 컴파일러만 사용(메모리 절약, 시작 빠름)
# - 코드 캐시·스레드 스택 상한 축소
ENTRYPOINT ["java", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=32m", "-Xss512k", "-XX:InitialRAMPercentage=20", "-XX:MaxRAMPercentage=45", "-jar", "/app.jar"]