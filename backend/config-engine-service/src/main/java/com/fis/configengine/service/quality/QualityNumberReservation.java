package com.fis.configengine.service.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.UserDirectory;
import com.fis.configengine.service.impl.DocTypeNumbering;
import com.fis.core.util.EnvironmentUtils;
import jakarta.validation.ValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/** Signed, user-bound number reservation. Reserving a form number never creates a business document. */
@Service
public class QualityNumberReservation {
    private final DocTypeNumbering numbering;
    private final DocTypeConfigService configs;
    private final UserDirectory users;
    private final ObjectMapper mapper;
    private final String configuredSecret;
    public QualityNumberReservation(DocTypeNumbering numbering, DocTypeConfigService configs, UserDirectory users,
                                    ObjectMapper mapper, @Value("${doc-numbering.reservation-secret:}") String secret) {
        this.numbering=numbering;this.configs=configs;this.users=users;this.mapper=mapper;this.configuredSecret=secret;
    }
    public record Request(String docTypeCode, String direction) { }
    public record Reservation(String docNo, String ticket) { }
    public record Claim(String docNo, String docTypeCode, String direction, String username, long expires) { }
    @Transactional
    public Reservation reserve(Request request) {
        var policy=QualityDocumentPolicy.of(configs.fetch(request.docTypeCode()),mapper);
        if(policy==null || !policy.lab() || !"IMPORT".equals(request.direction()))
            throw new ValidationException("Biểu mẫu không hỗ trợ cấp số trước khi lưu.");
        // Validate the signing key before consuming a counter value.
        signature("check");
        String number=numbering.next(request.docTypeCode(),request.direction(),Map.of());
        if(number==null || number.isBlank())throw new ValidationException("Chưa cấu hình nguyên tắc sinh số phiếu.");
        try {
            String body=Base64.getUrlEncoder().withoutPadding().encodeToString(mapper.writeValueAsBytes(
                    new Claim(number,request.docTypeCode(),request.direction(),users.currentUsername(),Instant.now().plusSeconds(86400).getEpochSecond())));
            return new Reservation(number,body+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(signature(body)));
        } catch(Exception e) { throw new IllegalStateException("Không cấp được số phiếu.",e); }
    }
    public String claim(String ticket,String code,String direction) {
        try {
            String[] parts=ticket.split("\\.",-1);
            if(parts.length!=2 || !MessageDigest.isEqual(signature(parts[0]),Base64.getUrlDecoder().decode(parts[1])))throw new IllegalArgumentException();
            Claim claim=mapper.readValue(Base64.getUrlDecoder().decode(parts[0]),Claim.class);
            if(!claim.docTypeCode().equals(code) || !claim.direction().equals(direction)
                    || !claim.username().equals(users.currentUsername()) || claim.expires()<Instant.now().getEpochSecond())throw new IllegalArgumentException();
            return claim.docNo();
        } catch(Exception e) { throw new ValidationException("Số phiếu đã cấp không hợp lệ hoặc hết hạn. Vui lòng cấp lại số phiếu."); }
    }
    private byte[] signature(String body) {
        String secret=configuredSecret==null || configuredSecret.isBlank() ? EnvironmentUtils.getEnv("MASTER_PASSWORD") : configuredSecret;
        if(secret==null || secret.isBlank())throw new IllegalStateException("Chưa cấu hình khóa ký phiếu cấp số.");
        try {
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            return mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        } catch(java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}
