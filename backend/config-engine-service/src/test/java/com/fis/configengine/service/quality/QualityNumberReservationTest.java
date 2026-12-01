package com.fis.configengine.service.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.*;
import com.fis.configengine.service.*;
import com.fis.configengine.service.impl.DocTypeNumbering;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class QualityNumberReservationTest {
    private final DocTypeNumbering numbers=mock(DocTypeNumbering.class);
    private final DocTypeConfigService configs=mock(DocTypeConfigService.class);
    private final UserDirectory users=mock(UserDirectory.class);
    private final QualityNumberReservation service=new QualityNumberReservation(numbers,configs,users,new ObjectMapper(),"test-secret-only-00000000000000000000");
    private void setup() {
        var config=new DocTypeConfigDto();var rule=new DocFieldRuleConfigDto();rule.setRuleKind("QUALITY_POLICY");
        rule.setRuleParam("{\"kind\":\"LAB\",\"processKey\":\"QLCL_LAB\"}");config.setRules(List.of(rule));
        when(configs.fetch("PKNCL")).thenReturn(config);when(users.currentUsername()).thenReturn("tester");
        when(numbers.next("PKNCL","IMPORT",Map.of())).thenReturn("PKNCL-0001-2026-CCKV1-QLCL");
    }
    @Test void reserveAndClaimRetainsTheNumberShownOnOpeningTheForm() {
        setup();var r=service.reserve(new QualityNumberReservation.Request("PKNCL","IMPORT"));
        assertThat(service.claim(r.ticket(),"PKNCL","IMPORT")).isEqualTo(r.docNo());
        verify(numbers,times(1)).next("PKNCL","IMPORT",Map.of());
    }
    @Test void anotherUserCannotReuseTheReservation() {
        setup();var r=service.reserve(new QualityNumberReservation.Request("PKNCL","IMPORT"));
        when(users.currentUsername()).thenReturn("another");
        String ticket=r.ticket();
        assertThatThrownBy(()->service.claim(ticket,"PKNCL","IMPORT")).isInstanceOf(ValidationException.class);
    }
    @Test void signedTicketCannotBeUsedForAnotherTypeOrDirection() {
        setup();var r=service.reserve(new QualityNumberReservation.Request("PKNCL","IMPORT"));
        String ticket=r.ticket();
        assertThatThrownBy(()->service.claim(ticket,"BBBGHSO","IMPORT")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(()->service.claim(ticket,"PKNCL","EXPORT")).isInstanceOf(ValidationException.class);
    }
    @Test void forgedNumberIsRejected() {
        setup();var r=service.reserve(new QualityNumberReservation.Request("PKNCL","IMPORT"));
        String[] parts=r.ticket().split("\\.");
        String body=new String(Base64.getUrlDecoder().decode(parts[0]),java.nio.charset.StandardCharsets.UTF_8).replace("0001","9999");
        String forged=Base64.getUrlEncoder().withoutPadding().encodeToString(body.getBytes(java.nio.charset.StandardCharsets.UTF_8))+"."+parts[1];
        assertThatThrownBy(()->service.claim(forged,"PKNCL","IMPORT")).isInstanceOf(ValidationException.class);
    }
    @Test void otherFormsCannotConsumeReservationCounters() {
        when(configs.fetch("OTHER")).thenReturn(new DocTypeConfigDto());
        var request=new QualityNumberReservation.Request("OTHER","IMPORT");
        assertThatThrownBy(()->service.reserve(request)).isInstanceOf(ValidationException.class);
        verifyNoInteractions(numbers);
    }
}
