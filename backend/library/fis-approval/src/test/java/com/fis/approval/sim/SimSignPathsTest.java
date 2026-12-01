package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Chỉ cho các đường ĐT §7; mọi mánh thoát khỏi tiền tố đều bị chặn 404. */
class SimSignPathsTest {

    @ParameterizedTest
    @ValueSource(strings = {"signer-profile/me", "signer-profile/me/sim-certificate", "signature-templates",
            "signature-templates/2cbf858c-6f0e-4b8e-9d5a-3b8f1f0d2a11/default", "transactions",
            "transactions/cda84e76-44e8-4030-84ea-f3673e40bb78/cancel",
            "transactions/cda84e76-44e8-4030-84ea-f3673e40bb78/documents/DTN-V246-01/content", "verify",
            "admin/signer-profiles", "admin/signer-profiles/abc"})
    void duongHopLe_duocPhep(String path) {
        assertThat(SimSignPaths.validate(path, null)).isEqualTo("/" + path);
    }

    @Test
    void giuNguyenQuery() {
        assertThat(SimSignPaths.validate("transactions", "sourceSystem=DTNN&sourceRef=DOC_HEADER%3A12%3AKEEPER&page=0"))
                .isEqualTo("/transactions?sourceSystem=DTNN&sourceRef=DOC_HEADER%3A12%3AKEEPER&page=0");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "actuator/health", "admin", "admin/users", "admin/other/signer-profiles", "../transactions",
            "transactions/../admin", "transactions/./x", "transactions//x", "transactions/%2e%2e/x", "transactions/%2E%2e/x",
            "transactions%2f..%2fadmin", "transactions\\x", "transactions;jsessionid=1", "transactions/x%00",
            "transactions/abc/events", "Transactions", "signer-profile-x", "transactions/x%0d%0aHost:evil"})
    void duongLa_biChan404(String path) {
        assertThatThrownBy(() -> SimSignPaths.validate(path, null)).isInstanceOf(SimSignException.class)
                .satisfies(e -> {
                    assertThat(((SimSignException) e).status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(((SimSignException) e).code()).isEqualTo("SIM_PATH_DENIED");
                });
    }

    @Test
    void queryNguyHiem_biChan() {
        assertThatThrownBy(() -> SimSignPaths.validate("transactions", "a=1#frag")).isInstanceOf(SimSignException.class);
        assertThatThrownBy(() -> SimSignPaths.validate("transactions", "a=1\r\nHost: x")).isInstanceOf(SimSignException.class);
        String tooLongQuery = "a=" + "x".repeat(2001);
        assertThatThrownBy(() -> SimSignPaths.validate("transactions", tooLongQuery))
                .isInstanceOf(SimSignException.class);
    }
}
