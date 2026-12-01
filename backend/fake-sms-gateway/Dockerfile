FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

ENV TZ="Asia/Ho_Chi_Minh"
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -Dfile.encoding=UTF-8"
ENV FAKE_SMS_DATA_DIR=/data

RUN apk update && apk add --no-cache curl tzdata \
    && cp /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && apk del tzdata

COPY build/libs/fake-sms-gateway-1.0.0.jar app.jar
# /data tao SAN va trao quyen trong image: volume co ten lan dau mount se chep quyen nay sang,
# nen appuser ghi duoc (bind mount thu muc host thi thu muc thuoc root -> khong ghi duoc).
RUN mkdir -p /data && chown -R appuser:appgroup /app /data

EXPOSE 8105

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
    CMD curl -f http://localhost:8105/actuator/health || exit 1

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
