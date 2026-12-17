FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /workspace
COPY backend backend
COPY database database
RUN mvn -f backend/pom.xml -pl ruoyi-admin -am package -DskipTests -B -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /workspace/backend/ruoyi-admin/target/ruoyi-admin.jar /app/ruoyi-admin.jar
EXPOSE 18080
ENTRYPOINT ["java", "-Xms512m", "-Xmx1024m", "-jar", "/app/ruoyi-admin.jar", "--spring.profiles.active=prod"]
