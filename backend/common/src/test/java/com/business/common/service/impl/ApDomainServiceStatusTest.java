package com.business.common.service.impl;

import com.business.common.dto.ApDomainDto;
import com.business.common.model.mapper.ApDomainMapper;
import com.business.common.repository.ApDomainRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Trạng thái dòng AP_DOMAIN hợp lệ theo CAT_STATUS của sheet BA: 1 Hiệu lực, 0 Hết hiệu lực, 3 Chưa hiệu lực. */
class ApDomainServiceStatusTest {

    private final MessageHelper messages = mock(MessageHelper.class);
    private final ApDomainRepository repository = mock(ApDomainRepository.class);
    private final ApDomainServiceImpl service = new ApDomainServiceImpl(messages, mock(ApDomainMapper.class));

    {
        ReflectionTestUtils.setField(service, "repo", repository);
    }

    private ApDomainDto dto(Integer status) {
        return ApDomainDto.builder().type("CAT_STATUS").code("3").name("Chưa hiệu lực").value("3").status(status).build();
    }

    private void validate(ApDomainDto dto) {
        ReflectionTestUtils.invokeMethod(service, "validateApDomain", dto);
    }

    @Test
    void acceptsHieuLucHetHieuLucAndChuaHieuLuc() {
        for (int status : new int[] {0, 1, 3}) {
            assertThatCode(() -> validate(dto(status))).doesNotThrowAnyException();
        }
    }

    @Test
    void rejectsNullAndUnknownStatus() {
        when(messages.getMessage("apDomain.validation.status.invalid")).thenReturn("E-STATUS");
        for (Integer status : new Integer[] {null, 2, 4, -1}) {
            ApDomainDto invalid = dto(status);
            assertThatThrownBy(() -> validate(invalid))
                    .isInstanceOf(ValidationException.class).hasMessage("E-STATUS");
        }
    }
}
