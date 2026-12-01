FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

RUN addgroup -S -g 1000 appgroup && adduser -S -u 1000 -G appgroup appuser

# Set timezone
ENV TZ="Asia/Ho_Chi_Minh"
RUN apk update && apk upgrade && apk add --no-cache curl tzdata \
    && cp /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && apk del tzdata

# Chỉ định TÊN JAR TƯỜNG MINH: gradle sinh cả api-gateway-1.0.0.jar (bootJar) lẫn
# api-gateway-1.0.0-plain.jar, nên "COPY build/libs/*.jar app.jar" khớp 2 nguồn và build lỗi.
COPY build/libs/api-gateway-1.0.0.jar app.jar
RUN chown -R appuser:appgroup /app

# Phải khớp server.port trong application.yml (8001), nếu lệch thì healthcheck và route đều sai.
ENV SERVER_PORT=8001
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

EXPOSE $SERVER_PORT

USER appuser

# 7. Healthcheck
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT}/actuator/health || exit 1

# 8. Entrypoint
# Dùng "sh -c" để biến $JAVA_OPTS và $SERVER_PORT được expand giá trị thực
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Djava.security.egd=file:/dev/./urandom -jar app.jar --server.port=${SERVER_PORT}"]