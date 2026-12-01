FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Create user app
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Set timezone
ENV TZ="Asia/Ho_Chi_Minh"

# JVM memory flags — nhỏ hơn 4 service nghiệp vụ: bpm-service không nạp entity/JPA, chỉ chạy
# engine Flowable + async executor. Tăng khi số instance đồng thời lên cao.
ENV JAVA_TOOL_OPTIONS="\
 -XX:+UseG1GC -Xms1g -Xmx3g -XX:MaxGCPauseMillis=200 -XX:+ParallelRefProcEnabled \
 -XX:+UseStringDeduplication \
 -Xss256k -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=128m \
 -XX:MaxDirectMemorySize=128m -XX:ActiveProcessorCount=2 \
 -Dfile.encoding=UTF-8 -Dcom.sun.management.jmxremote=false \
 -Djava.security.egd=file:/dev/urandom"

RUN apk update && apk upgrade && apk add --no-cache curl tzdata \
    && cp /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && apk del tzdata

COPY build/libs/bpm-service-1.0.0.jar app.jar
RUN chown -R appuser:appgroup /app

EXPOSE 8086

# Khác 4 service nghiệp vụ ở 2 con số, cả hai đều vì lần khởi động ĐẦU TIÊN engine tự tạo 45
# bảng ACT_* trên schema rỗng:
#   start-period 90s (không phải 30s) — để lần dựng schema đó không bị tính là unhealthy;
#   interval 10s (không phải 30s)     — để health lật sang healthy NGAY khi app sẵn sàng.
# Gate deploy trong .gitlab-ci.yml chỉ chờ tối đa 150s; với interval 30s thì riêng nhịp kiểm tra
# đã có thể ăn hết 30s cuối và job fail oan ở đúng lần deploy đầu tiên.
HEALTHCHECK --interval=10s --timeout=5s --start-period=90s --retries=3 \
    CMD curl -f http://localhost:8086/api/actuator/health || exit 1

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
