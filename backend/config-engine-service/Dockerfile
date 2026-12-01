FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Create user app
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Set timezone
ENV TZ="Asia/Ho_Chi_Minh"

# JVM memory flags
ENV JAVA_TOOL_OPTIONS="\
 -XX:+UseG1GC -Xms4g -Xmx8g -XX:MaxGCPauseMillis=200 -XX:+ParallelRefProcEnabled \
 -XX:+UseStringDeduplication \
 -Xss256k -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=128m \
 -XX:MaxDirectMemorySize=128m -XX:ActiveProcessorCount=2 \
 -Dfile.encoding=UTF-8 -Dcom.sun.management.jmxremote=false \
 -Djava.security.egd=file:/dev/urandom"

RUN apk update && apk upgrade && apk add --no-cache curl tzdata \
    && cp /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && apk del tzdata

COPY build/libs/config-engine-service-1.0.0.jar app.jar
RUN chown -R appuser:appgroup /app

EXPOSE 8104

# Docker healthcheck
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD curl -f http://localhost:8104/api/actuator/health || exit 1

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
