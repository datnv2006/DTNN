package com.fis.configengine.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** JSON {@code processKey} client gửi không bao giờ thành quy trình của chứng từ, chỉ giữ để so khớp (T-107 D-3). */
class DocHeaderDtoProcessKeyJsonTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void processKeyFromClientGoesToRequestedOnly() throws Exception {
        DocHeaderDto dto = mapper.readValue("{\"processKey\":\"NHAP_VT_DTHAU\",\"docTypeCode\":\"LNK\"}", DocHeaderDto.class);
        assertThat(dto.getProcessKey()).isNull();
        assertThat(dto.getRequestedProcessKey()).isEqualTo("NHAP_VT_DTHAU");
    }

    @Test
    void serializationShowsStoredProcessKeyOnly() throws Exception {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setProcessKey("NHAP_LTM_DTHAU");
        dto.setRequestedProcessKey("X");
        String json = mapper.writeValueAsString(dto);
        assertThat(json).contains("\"processKey\":\"NHAP_LTM_DTHAU\"").doesNotContain("requestedProcessKey").doesNotContain("\"X\"");
    }
}
