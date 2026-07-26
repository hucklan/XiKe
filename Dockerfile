# ============================================================
# 析客 Xike — 后端 Dockerfile（多阶段构建）
# ============================================================

# ---- Stage 1: 编译 ----
# ---- Stage 1: 编译 ----
FROM maven:3.9-eclipse-temurin-25-alpine AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn dependency:go-offline -q 2>/dev/null || true
COPY src src/
RUN mvn package -DskipTests -q

# ---- Stage 2: 运行 ----
FROM eclipse-temurin:25-jre-alpine
RUN apk update && apk add --no-cache curl && rm -rf /var/cache/apk/*
WORKDIR /app
COPY --from=builder /build/target/app.jar app.jar
RUN test -f /app/app.jar || (echo "JAR MISSING!" && ls -la /app/ && exit 1)
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD curl -f http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
