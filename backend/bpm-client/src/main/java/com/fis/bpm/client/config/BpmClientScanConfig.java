package com.fis.bpm.client.config;

import org.springframework.context.annotation.ComponentScan;

/**
 * Component-scan cho module {@code bpm-client}. Service nào cần gọi bpm-service thì thêm
 * {@code @Import(BpmClientScanConfig.class)} vào lớp {@code *Application} của mình.
 *
 * <p><b>Cố ý KHÔNG nhét {@code com.fis.bpm.client} vào {@code ComponentScanConfig} hay
 * {@code BcaCommonScanConfig}.</b> Hai config đó được MỌI service import; thêm vào đó là
 * {@link BpmRestClientConfig} bật ở cả 6 service, mà nó
 * {@code Assert.isTrue(hasText(baseUrl))} ngay trong constructor — service nào không khai
 * {@code bpm.client.base-url} sẽ <b>sập lúc khởi động</b>, không phải lúc gọi. Bản BCA gộp vào
 * {@code BcaCommonScanConfig} được vì bên đó chỉ có 2 service tiêu thụ và cả 2 đều khai config.
 *
 * <p>Kèm theo khi import, service PHẢI khai trong {@code backend.yml}:
 * <pre>
 * bpm:
 *   client:
 *     rest-client-enabled: true
 *     base-url: ${BPM_SERVICE_URI:http://bpm-service-api:8086/api}
 *     auth-mode: NONE
 *     interceptors:
 *       - com.fis.bpm.client.interceptor.ClientTokenRelayInterceptor
 * </pre>
 *
 * @author system
 * @since 2026-08-21
 */
@ComponentScan(basePackages = "com.fis.bpm.client")
public class BpmClientScanConfig {
}
