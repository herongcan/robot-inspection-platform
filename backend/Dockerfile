FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY . .
ARG MAVEN_PROXY=
RUN if [ -n "$MAVEN_PROXY" ]; then \
      host="${MAVEN_PROXY%%:*}"; port="${MAVEN_PROXY##*:}"; \
      sed -i "s|</mirrors>|</mirrors><proxies><proxy><id>build-proxy</id><active>true</active><protocol>http</protocol><host>${host}</host><port>${port}</port><nonProxyHosts>localhost\|127.0.0.1\|*.local</nonProxyHosts></proxy></proxies>|" maven-settings.xml; \
    fi && mvn -B -q -s maven-settings.xml -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /workspace/platform/target/platform-0.1.0.jar app.jar
RUN mkdir -p /app/data/images
EXPOSE 8080 19000
ENV IMAGE_DIR=/app/data/images TZ=Asia/Shanghai
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=12 \
  CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "/app/app.jar"]
