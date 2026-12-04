# 多阶段构建：构建阶段用 Maven + JDK 17，运行阶段只用 JRE 17。
# 构建：docker build -t phoebe:local .
# Web：docker run -p 8080:8080 phoebe:local
# 定时任务（同一个镜像，K8s CronJob 用）：docker run phoebe:local --spring.profiles.active=mysql,task task updateQaQualityTask

# ---------- 构建阶段 ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# 先只拷 pom 下载依赖：pom 不变时这一层走缓存，改代码不用重新下依赖
COPY pom.xml .
COPY phoebe-common/pom.xml phoebe-common/
COPY phoebe-domain/pom.xml phoebe-domain/
COPY phoebe-simulator/pom.xml phoebe-simulator/
COPY phoebe-web/pom.xml phoebe-web/
RUN mvn -B -q dependency:go-offline -DexcludeArtifactIds=phoebe-common,phoebe-domain,phoebe-simulator || true
COPY . .
RUN mvn -B -q package -DskipTests \
 && mkdir /layers && cd /layers \
 && java -Djarmode=layertools -jar /src/phoebe-web/target/phoebe.jar extract

# ---------- 运行阶段 ----------
FROM eclipse-temurin:17-jre
RUN groupadd --system phoebe && useradd --system --gid phoebe --home /app phoebe \
 && apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
# 按变化频率分层：依赖 → Spring Boot loader → 快照依赖 → 应用代码；发版通常只重传最后一层
# 用 COPY --chown 而不是事后 chown -R：后者会把所有文件再复制一层，镜像凭空多出 100MB
COPY --from=build --chown=phoebe:phoebe /layers/dependencies/ ./
COPY --from=build --chown=phoebe:phoebe /layers/spring-boot-loader/ ./
COPY --from=build --chown=phoebe:phoebe /layers/snapshot-dependencies/ ./
COPY --from=build --chown=phoebe:phoebe /layers/application/ ./
RUN mkdir -p /app/data/uploads && chown phoebe:phoebe /app /app/data /app/data/uploads
USER phoebe

# 容器感知内存：堆按容器内存限制的 75% 计算，不按宿主机
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8" \
    TZ=Asia/Shanghai
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
  CMD curl -fs http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher \"$@\"", "--"]
