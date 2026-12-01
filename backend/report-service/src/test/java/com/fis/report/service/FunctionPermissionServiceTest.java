package com.fis.report.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Chính sách (hanx 28/10): đăng nhập là đủ quyền. Dù JWT có {@code report_functions} đầy đủ, rỗng hay
 * không có claim, mọi chức năng báo cáo đều được dùng — KHÔNG còn fail-closed theo claim.
 */
class FunctionPermissionServiceTest {

    private final FunctionPermissionService svc = new FunctionPermissionService();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void authWith(String claimName, Object claimValue) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).subject("u1")
                .claim(claimName, claimValue).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void khongJwt_choPhepTatCa() {
        assertThat(svc.grantedCodes()).isEmpty();
        assertThat(svc.canAccess("REPORT_MANAGEMENT")).isTrue();
    }

    @Test
    void coJwtKhongCoClaimBaoCao_vanDuQuyen() {
        authWith("other", "x");
        assertThat(svc.grantedCodes()).isEmpty();
        assertThat(svc.canAccess("RPT_A")).isTrue();
        assertThatCode(() -> svc.require("RPT_A")).doesNotThrowAnyException();
    }

    @Test
    void coJwtClaimRong_vanDuQuyen() {
        authWith("report_functions", List.of());
        assertThat(svc.canAccess("RPT_A")).isTrue();
        assertThatCode(() -> svc.require("REPORT_MANAGEMENT")).doesNotThrowAnyException();
    }

    @Test
    void coJwtClaimChiMotMa_khongBiGioiHanTheoMaDo() {
        authWith("report_functions", List.of("RPT_A"));
        assertThat(svc.canAccess("RPT_B")).isTrue();
        assertThat(svc.grantedCodes()).isEmpty();
    }
}
