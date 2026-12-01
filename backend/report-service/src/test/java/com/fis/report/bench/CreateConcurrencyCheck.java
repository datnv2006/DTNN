package com.fis.report.bench;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Kiểm tra thủ công khóa chống tạo báo cáo trùng: gửi 20 yêu cầu create cùng đơn vị/kỳ/Đợt nhập cùng lúc.
 * Chạy với endpoint của tài khoản thử nghiệm đã được gán đơn vị và biến môi trường
 * QUALITY_REPORT_BEARER_TOKEN; một bản DRAFT sẽ được giữ lại.
 * Ví dụ: CreateConcurrencyCheck http://localhost:8095/api/quality-report/create CLGNK 2025 2
 */
public final class CreateConcurrencyCheck {

    private static final int REQUEST_COUNT = 20;
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            throw new IllegalArgumentException("Usage: <create-url> <report-code> <year> <IMP_BATCH_PARAM-code>");
        }

        URI endpoint = URI.create(args[0]);
        String token = System.getenv("QUALITY_REPORT_BEARER_TOKEN");
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Set QUALITY_REPORT_BEARER_TOKEN for the test account");
        }
        String reportCode = args[1];
        int year = Integer.parseInt(args[2]);
        int batch = Integer.parseInt(args[3]);
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        CountDownLatch ready = new CountDownLatch(REQUEST_COUNT);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Result>> results = new ArrayList<>(REQUEST_COUNT);

        try (ExecutorService executor = Executors.newFixedThreadPool(REQUEST_COUNT)) {
            for (int i = 0; i < REQUEST_COUNT; i++) {
                results.add(executor.submit(() -> sendCreate(
                        client, endpoint, token, reportCode, year, batch, ready, start)));
            }
            ready.await();
            start.countDown();

            List<Result> completed = new ArrayList<>(REQUEST_COUNT);
            for (Future<Result> result : results) {
                completed.add(result.get());
            }
            report(completed);
        }
    }

    private static Result sendCreate(HttpClient client, URI endpoint, String token, String reportCode,
                                     int year, int batch,
                                     CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            start.await();
            String body = JSON.writeValueAsString(Map.of(
                    "reportConfigCode", reportCode,
                    "params", Map.of(
                            "CHUKYBC", "N",
                            "NAM", year,
                            "DOT_NHAP", batch)));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofMinutes(2))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Result(response.statusCode(), response.body());
        } catch (Exception exception) {
            return new Result(0, exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    private static void report(List<Result> results) {
        long created = results.stream().filter(Result::created).count();
        long duplicates = results.stream().filter(Result::duplicate).count();
        long unexpected = results.size() - created - duplicates;

        System.out.printf("CreateConcurrencyCheck: created=%d, duplicate(E-06)=%d, unexpected=%d%n",
                created, duplicates, unexpected);
        results.stream()
                .filter(result -> !result.created() && !result.duplicate())
                .forEach(result -> System.out.printf("Unexpected HTTP %d: %s%n",
                        result.status(), result.body()));

        if (created != 1 || duplicates != REQUEST_COUNT - 1 || unexpected != 0) {
            throw new IllegalStateException("Expected exactly one created report and 19 E-06 duplicate responses");
        }
        System.out.println("PASS: exactly one DRAFT was created; the other 19 requests received E-06.");
    }

    private record Result(int status, String body) {
        private boolean created() {
            return status >= 200 && status < 300;
        }

        private boolean duplicate() {
            if (status != 400 || body == null) {
                return false;
            }
            try {
                String detail = JSON.readTree(body).path("detail").asText();
                return detail.startsWith("Đã tồn tại báo cáo") || detail.startsWith("A report already exists");
            } catch (Exception ignored) {
                return false;
            }
        }
    }

    private CreateConcurrencyCheck() {
    }
}
