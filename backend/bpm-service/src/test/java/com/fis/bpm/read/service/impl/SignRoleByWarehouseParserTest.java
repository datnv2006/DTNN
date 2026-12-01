package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.model.ApprovalStepDef.WarehouseSignRole;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SignRoleByWarehouseParserTest {

    @Test
    void parsesValidRows() {
        List<WarehouseSignRole> r = SignRoleByWarehouseParser.parse("s",
                "[{\"warehouseId\":12,\"signRole\":\"DIRECTOR\",\"scopeLevel\":\"BRANCH\"},"
                        + "{\"warehouseId\":\"13\",\"signRole\":\"DEPUTY\"}]");
        assertThat(r).containsExactly(new WarehouseSignRole(12L, "DIRECTOR", "BRANCH"),
                new WarehouseSignRole(13L, "DEPUTY", null));
    }

    @Test
    void emptyOrMissingGivesEmpty() {
        assertThat(SignRoleByWarehouseParser.parse("s", null)).isEmpty();
        assertThat(SignRoleByWarehouseParser.parse("s", "  ")).isEmpty();
        assertThat(SignRoleByWarehouseParser.parse("s", "[]")).isEmpty();
    }

    @Test
    void malformedJsonGivesEmptyWithoutException() {
        assertThat(SignRoleByWarehouseParser.parse("s", "[{\"warehouseId\":12,")).isEmpty();
        assertThat(SignRoleByWarehouseParser.parse("s", "not json")).isEmpty();
        assertThat(SignRoleByWarehouseParser.parse("s", "{\"warehouseId\":12}")).isEmpty();
    }

    @Test
    void skipsRowsWithoutWarehouseOrRoleAndKeepsFirstDuplicate() {
        List<WarehouseSignRole> r = SignRoleByWarehouseParser.parse("s",
                "[{\"signRole\":\"A\"},{\"warehouseId\":1},{\"warehouseId\":\"x\",\"signRole\":\"A\"},null,"
                        + "{\"warehouseId\":5,\"signRole\":\"A\"},{\"warehouseId\":5,\"signRole\":\"B\"}]");
        assertThat(r).containsExactly(new WarehouseSignRole(5L, "A", null));
    }

    @Test
    void rawOverSizeCapIsTreatedAsEmpty() {
        String row = "{\"warehouseId\":1,\"signRole\":\"A\"}";
        String huge = "[" + row + " ".repeat(SignRoleByWarehouseParser.MAX_RAW_CHARS) + "]";
        assertThat(SignRoleByWarehouseParser.parse("s", huge)).isEmpty();
    }

    @Test
    void rowsOverCapAreTreatedAsEmpty_exactlyAtCapIsKept() {
        assertThat(SignRoleByWarehouseParser.parse("s", rows(SignRoleByWarehouseParser.MAX_ROWS)))
                .hasSize(SignRoleByWarehouseParser.MAX_ROWS);
        assertThat(SignRoleByWarehouseParser.parse("s", rows(SignRoleByWarehouseParser.MAX_ROWS + 1))).isEmpty();
    }

    private static String rows(int n) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 1; i <= n; i++) {
            sb.append(i > 1 ? "," : "").append("{\"warehouseId\":").append(i).append(",\"signRole\":\"A\"}");
        }
        return sb.append(']').toString();
    }

    @Test
    void warnLogNeverCarriesRawValue_onlyLengthAndSanitisedHead() {
        Logger logger = (Logger) LoggerFactory.getLogger(SignRoleByWarehouseParser.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            String raw = "{bad\r\nFAKE LOG LINE" + "S".repeat(1000) + "TAIL-SECRET";
            assertThat(SignRoleByWarehouseParser.parse("s", raw)).isEmpty();
            String msg = appender.list.get(0).getFormattedMessage();
            assertThat(msg).contains(String.valueOf(raw.length())).doesNotContain("\r").doesNotContain("\n")
                    .doesNotContain("TAIL-SECRET");
            assertThat(msg.length()).isLessThan(SignRoleByWarehouseParser.LOG_PREVIEW_CHARS + 200);
        } finally {
            logger.detachAppender(appender);
        }
    }
}
