package com.fis.report.service.impl;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReportApiServiceImplTest {

    @Test
    void parseParamCodes_sqlIgnoresBindsInLiteralsAndComments() {
        String contents = """
                SELECT TO_CHAR(SYSDATE, 'HH24:MI') AS current_time
                FROM dual
                WHERE loai = :loai
                  AND note = q'[time :MI]'
                  -- ignored :line_param
                  /* ignored :block_param */
                """;

        assertThat(ReportApiServiceImpl.parseParamCodes(contents, ReportApiServiceImpl.TYPE_SQL))
                .containsExactly("loai");
    }

    @Test
    void parseParamCodes_sqlKeepsRepeatedBindParametersUniqueAndOrdered() {
        assertThat(ReportApiServiceImpl.parseParamCodes(
                "SELECT * FROM items WHERE loai = :loai OR parent_loai = :loai",
                ReportApiServiceImpl.TYPE_SQL))
                .containsExactly("loai");
    }
}
