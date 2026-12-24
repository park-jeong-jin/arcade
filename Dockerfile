# 화면과 서버를 한 이미지로 묶는다. 서버가 화면 파일도 내보내서 주소 하나로 접속한다
FROM node:22-alpine AS client
WORKDIR /app
COPY chat-client/package*.json ./
RUN npm ci
COPY chat-client/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /app
COPY chat-server/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY chat-server/src ./src
COPY --from=client /app/dist ./src/main/resources/static
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
COPY --from=server /app/target/chat-server-*.jar /app.jar
USER nobody
# 무료 서버(메모리 512MB)에 맞춘다. 포트는 PORT 환경변수(없으면 8080)
CMD ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app.jar"]
