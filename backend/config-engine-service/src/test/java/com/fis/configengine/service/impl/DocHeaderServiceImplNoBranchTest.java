package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Gửi duyệt: lỗi "No outgoing sequence flow" của Flowable ⇒ 400 rõ ràng; lỗi khác giữ nguyên. */
class DocHeaderServiceImplNoBranchTest {

    private DocHeaderServiceImpl service;
    private Object[] lastArgs;

    @BeforeEach
    void setUp() {
        service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> {
            lastArgs = inv.getRawArguments().length > 1 ? (Object[]) inv.getRawArguments()[1] : null;
            return inv.getArgument(0);
        });
        ReflectionTestUtils.setField(service, "messageHelper", messages);
    }

    private static DocHeader doc() {
        DocHeader d = new DocHeader();
        d.setDocTypeCode("BBKTKT");
        d.setProcessKey("NHAP_LTM_DTHAU");
        return d;
    }

    private RuntimeException translate(RuntimeException e) {
        return ReflectionTestUtils.invokeMethod(service, "noMatchingBranchOrOriginal", doc(), e);
    }

    @Test
    void noOutgoingFlowBecomesClearValidationError() {
        RuntimeException raw = new BadRequestException("Start process thất bại: No outgoing sequence flow of the "
                + "exclusive gateway 'KHU_VUC_gw' could be selected for continuing the process");
        RuntimeException result = translate(new IllegalStateException("wrap", raw));

        assertThat(result).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.submit.noMatchingBranch");
        assertThat(lastArgs).containsExactly("BBKTKT", "NHAP_LTM_DTHAU", "KHU_VUC_gw");
    }

    @Test
    void otherErrorsAreUntouched() {
        RuntimeException other = new BadRequestException("Start process thất bại: khác");
        assertThat(translate(other)).isSameAs(other);
    }

    @Test
    void gatewayOnOtherVariableUsesSameNeutralMessage() {
        RuntimeException raw = new BadRequestException("No outgoing sequence flow of the exclusive gateway "
                + "'BBLM_VT_g1' could be selected for continuing the process");
        assertThat(translate(raw)).isInstanceOf(ValidationException.class);
        assertThat(lastArgs).containsExactly("BBKTKT", "NHAP_LTM_DTHAU", "BBLM_VT_g1");
    }

    @Test
    void messageIsNeutralAndCarriesErrorCode() throws Exception {
        for (String file : new String[] {"messages.properties", "messages_vi.properties"}) {
            java.util.Properties props = new java.util.Properties();
            try (var in = getClass().getResourceAsStream("/messages/" + file)) {
                props.load(in);
            }
            String text = props.getProperty("businessMinutes.submit.noMatchingBranch");
            assertThat(text).contains("{0}", "{1}", "{2}", "SUBMIT_NO_MATCHING_BRANCH")
                    .doesNotContainIgnoringCase("does not belong").doesNotContain("không thuộc");
        }
    }
}
