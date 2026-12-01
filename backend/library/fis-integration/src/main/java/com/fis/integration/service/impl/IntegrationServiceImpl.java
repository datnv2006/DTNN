package com.fis.integration.service.impl;

import com.fis.core.helper.RestClientHelper;
import com.fis.integration.auth.AuthApplier;
import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.integration.exception.IntegrationException;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.model.IntegrationRequest;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.reliability.DeadLetterPublisher;
import com.fis.integration.reliability.IdempotencyGuard;
import com.fis.integration.reliability.ResultChecker;
import com.fis.integration.reliability.RetryExecutor;
import com.fis.integration.security.MessageSigner;
import com.fis.integration.security.SignatureVerifier;
import com.fis.integration.service.EndpointConfigService;
import com.fis.integration.service.IntegrationService;
import com.fis.integration.template.ResponseExtractor;
import com.fis.integration.template.TemplateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Điều phối pipeline gọi bên thứ 3: resolve cấu hình → (idempotency) → dựng URL/header/body động
 * → ký số → gọi (retry) → verify + result-check → trích + ánh xạ → (dead-letter khi lỗi).
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntegrationServiceImpl implements IntegrationService {

    private final EndpointConfigService endpointConfigService;
    private final TemplateService templateService;
    private final ResponseExtractor responseExtractor;
    private final AuthApplier authApplier;
    private final MessageSigner messageSigner;
    private final SignatureVerifier signatureVerifier;
    private final RetryExecutor retryExecutor;
    private final IdempotencyGuard idempotencyGuard;
    private final DeadLetterPublisher deadLetterPublisher;
    private final ResultChecker resultChecker;
    private final RestClientHelper restClientHelper;
    private final IntegrationProperties properties;

    @Override
    public IntegrationResult execute(String code, Map<String, Object> input) {
        return execute(code, IntegrationRequest.builder().input(input).build());
    }

    @Override
    public IntegrationResult execute(String code, IntegrationRequest request) {
        Map<String, Object> input = request.getInput() == null ? Map.of() : request.getInput();
        EndpointConfig cfg = endpointConfigService.resolve(code);

        boolean idempotent = properties.getIdempotency().isEnabled()
                && cfg.isIdempotencyEnabled()
                && StringUtils.hasText(request.getIdempotencyKey());
        String idemKey = request.getIdempotencyKey();
        String owner = UUID.randomUUID().toString();

        if (idempotent) {
            Optional<IntegrationResult> cached = idempotencyGuard.findCached(code, idemKey);
            if (cached.isPresent()) {
                return markDuplicate(cached.get());
            }
            if (!idempotencyGuard.acquire(code, idemKey, owner)) {
                // Có tiến trình khác đang xử lý; kiểm tra lại kết quả.
                return idempotencyGuard.findCached(code, idemKey)
                        .map(this::markDuplicate)
                        .orElseGet(() -> IntegrationResult.fail("IN_PROGRESS", "Yêu cầu trùng đang được xử lý"));
            }
        }

        try {
            IntegrationResult result = doCall(cfg, input);
            if (idempotent) {
                idempotencyGuard.storeResult(code, idemKey, result);
            }
            return result;
        } catch (Exception ex) {
            if (idempotent) {
                idempotencyGuard.release(code, idemKey, owner);
            }
            deadLetterPublisher.publish(code, input, ex);
            log.error("Gọi tích hợp thất bại (endpoint={}): {}", code, ex.getMessage(), ex);
            if (ex instanceof IntegrationException ie) {
                return IntegrationResult.fail(ie.getCode(), ie.getMessage());
            }
            return IntegrationResult.fail("CALL_FAILED", ex.getMessage());
        }
    }

    // region Pipeline

    private IntegrationResult doCall(EndpointConfig cfg, Map<String, Object> input) {
        Map<String, Object> model = new HashMap<>();
        model.put("input", input);

        // [4] Dựng URL / header / body động
        String url = buildUrl(cfg, model);
        String body = templateService.render(cfg.getRequestTemplate(), model);
        Map<String, String> renderedHeaders = templateService.renderHeaders(cfg.getHeaderTemplate(), model);

        // [5] Ký số (NoOp mặc định)
        Map<String, String> signatureHeaders = messageSigner.sign(body, cfg);

        HttpHeaders headers = authApplier.apply(renderedHeaders, signatureHeaders, cfg);
        HttpMethod method = resolveMethod(cfg.getHttpMethod());
        Object requestBody = StringUtils.hasText(body) ? body : null;

        // [6] Gọi bên thứ 3 (retry backoff)
        String response = retryExecutor.call(cfg, () ->
                restClientHelper.exchange(method, url, headers, null, null, requestBody, String.class));

        // [7] Verify chữ ký + kiểm tra nghiệp vụ
        signatureVerifier.verify(response, cfg);
        resultChecker.check(cfg, response);

        // [8] Trích giá trị → field mình (map tên trường qua responseExtract)
        Map<String, Object> extracted = responseExtractor.extract(response, cfg.getResponseExtract());

        return IntegrationResult.ok(extracted, response);
    }

    private String buildUrl(EndpointConfig cfg, Map<String, Object> model) {
        String base = cfg.getBaseUrl() == null ? "" : cfg.getBaseUrl().trim();
        String path = templateService.render(cfg.getPath(), model);
        if (!StringUtils.hasText(path)) {
            return base;
        }
        if (base.endsWith("/") && path.startsWith("/")) {
            return base + path.substring(1);
        }
        if (!base.endsWith("/") && !path.startsWith("/")) {
            return base + "/" + path;
        }
        return base + path;
    }

    private HttpMethod resolveMethod(String method) {
        if (!StringUtils.hasText(method)) {
            throw new IntegrationException("CONFIG_INVALID", "httpMethod trống");
        }
        return HttpMethod.valueOf(method.trim().toUpperCase());
    }

    private IntegrationResult markDuplicate(IntegrationResult result) {
        if (result != null) {
            result.setDuplicate(true);
        }
        return result;
    }

    // endregion
}
