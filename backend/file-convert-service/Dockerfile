# Java 17 JRE + LibreOffice + fonts + timezone VN
FROM eclipse-temurin:21-jre-alpine

# Timezone & temp dir (giảm I/O đĩa nếu mount tmpfs) ---
ENV TZ="Asia/Ho_Chi_Minh"
ENV TMPDIR=/var/tmp/lo-cache

# Cài LibreOffice
RUN apk update && apk upgrade --no-cache \
 && apk add --no-cache \
      tzdata \
      curl \
      libreoffice-common \
      libreoffice-writer \
      libreoffice-calc \
      libreoffice-impress \
      ttf-dejavu \
      ttf-liberation \
      font-noto \
 && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone


RUN addgroup -S appgroup && adduser -S appuser -G appgroup -h /home/appuser -D \
 && mkdir -p ${TMPDIR} \
 && chown -R appuser:appgroup ${TMPDIR}

WORKDIR /app

# Create user app
COPY --chown=appuser:appgroup build/libs/file-convert-service-1.0.0.jar app.jar

RUN rm -rf /var/cache/apk/* /tmp/*

# HTTP + UNO ports (mỗi port = 1 tiến trình LibreOffice để xử lý song song)
EXPOSE 8090 2002-2003

# Docker healthcheck
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD curl -f http://localhost:8090/actuator/health || exit 1

USER appuser

# JVM flags: tận dụng resource container, headless, fail-fast khi OOM
ENTRYPOINT ["java","-XX:+UseContainerSupport","-XX:MaxRAMPercentage=75.0","-XX:+ExitOnOutOfMemoryError","-Djava.awt.headless=true","-jar","/app/app.jar"]
