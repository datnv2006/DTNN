package com.fis.report.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportGroupDtoTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void distinguishesMissingParentIdFromExplicitNull() throws Exception {
        ReportGroupDto omitted = objectMapper.readValue("{}", ReportGroupDto.class);
        ReportGroupDto explicitNull = objectMapper.readValue("{\"parentId\":null}", ReportGroupDto.class);

        assertFalse(omitted.isParentIdSpecified());
        assertTrue(explicitNull.isParentIdSpecified());
    }
}
