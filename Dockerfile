# ============================================================
# 析客 Xike — 后端 Dockerfile（多阶段构建）
# ============================================================

# ---- Stage 1: 编译 ----
# ---- Stage 1: 编译 ----
FROM maven:3.9-eclipse-temurin-25-alpine AS builder
# 阿里云 Maven 镜像加速
COPY docker/maven/settings.xml /root/.m2/settings.xml
WORKDIR /build
COPY pom.xml .
RUN mvn dependency:go-offline -q 2>/dev/null || true
COPY src src/
RUN mvn package -DskipTests -q

# ---- Stage 2: 运行 ----
FROM eclipse-temurin:25-jre-alpine
# Alpine CDN 偶尔不可用，healthcheck 改用 Java 自检
WORKDIR /app
COPY --from=builder /build/target/app.jar app.jar
RUN test -f /app/app.jar || (echo "JAR MISSING!" && exit 1)
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --retries=3 \
  CMD pgrep -f "java" > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
