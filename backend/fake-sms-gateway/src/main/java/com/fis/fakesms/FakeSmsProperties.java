package com.fis.fakesms;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Khối {@code fake-sms.*}.
 *
 * @param dataDir             thư mục chứa file {@code sms-yyyy-MM-dd.jsonl} (volume Docker)
 * @param failSuffix          số điện thoại kết thúc bằng chuỗi này ⇒ HTTP 200 nhưng {@code code=1}
 *                            (lỗi nghiệp vụ, notify ghi FAILED qua RESULT_CHECK)
 * @param unavailableSuffix   số kết thúc bằng chuỗi này ⇒ HTTP 503 (gateway sập)
 */
@ConfigurationProperties(prefix = "fake-sms")
public record FakeSmsProperties(Path dataDir, String failSuffix, String unavailableSuffix) {
}
