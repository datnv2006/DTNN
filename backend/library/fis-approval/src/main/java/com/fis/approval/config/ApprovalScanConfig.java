package com.fis.approval.config;

import org.springframework.context.annotation.ComponentScan;

/**
 * Component-scan cho {@code fis-approval}. Service nào có luồng ký duyệt thì {@code @Import(ApprovalScanConfig.class)}
 * cùng {@code BpmClientScanConfig}, rồi thêm {@code classpath:messages/approval} vào {@code backend.message-basenames}.
 *
 * <p><b>Cố ý không bỏ vào {@code common}</b>: {@code common} nhúng vào 7 service và quét cả package — code duyệt kéo
 * theo {@code bpm-client} (sập lúc khởi động nếu thiếu {@code bpm.client.base-url}) lọt vào log/notify/bpm-service.</p>
 *
 * <pre>
 * approval:
 *   sign:
 *     default-mode: PDF
 *     endpoint-code: SIGN_PDF      # dòng ITG_ENDPOINT của API ký số (fis-integration)
 * </pre>
 */
@ComponentScan(basePackages = "com.fis.approval")
public class ApprovalScanConfig {
}
