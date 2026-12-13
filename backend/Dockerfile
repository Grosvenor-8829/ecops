# =====================================================================
# ECops 后端镜像：Java 21 构建 + JRE 21 运行
# =====================================================================
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /workspace/target/ecops-backend-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
