package com.fis.category.service.impl;

import com.fis.category.dto.EndpointConfigDto;
import com.fis.category.model.mapper.EndpointConfigMapper;
import com.fis.category.model.request.EndpointConfigFilterRequest;
import com.fis.category.model.response.EndpointUsageRes;
import com.fis.category.repository.EndpointUsageRepository;
import com.fis.category.service.EndpointCredentialCipher;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Danh mục Điểm kết nối — luật kiểm tra của người khai và 2 chỗ dễ hỏng âm thầm.
 *
 * <p>Dùng mapper THẬT (MapStruct) chứ không mock: 5 cột mới bổ sung vào {@code ItgEndpoint}
 * (ENDPOINT_TYPE · CACHE_TTL_SEC · VALUE_FIELD · LABEL_FIELD · FILE_PART_NAME) chỉ đi qua được
 * nếu entity đã ánh xạ thật; mock mapper sẽ nuốt mất lỗi đó.
 *
 * @author system
 * @since 2026-09-23
 */
class EndpointConfigCatalogServiceImplTest {

    /**
     * Bộ mã hoá giả, cùng dạng đầu ra {@code v2:...} với {@code EncryptionUtils.DEFAULT_ENCRYPTOR}
     * (môi trường test không có MASTER_PASSWORD). Thuật toán thật kiểm ở {@code EndpointCredentialCipherTest}.
     */
    private static final java.util.function.UnaryOperator<String> FAKE_ENCRYPTOR =
            message -> "v2:" + new StringBuilder(message).reverse();

    private ItgEndpointRepository repository;
    private EndpointUsageRepository usageRepository;
    private EndpointConfigCatalogServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ItgEndpointRepository.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        // Kèm tham số vào chuỗi để kiểm được nội dung thông báo (vd danh sách "Đang dùng ở").
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0) + " " + inv.getArgument(1));
        // Thông báo 2 tham số (nhãn trường + giới hạn), vd "endpointConfig.validation.maxLength".
        when(messageHelper.getMessage(anyString(), any(), any()))
                .thenAnswer(inv -> inv.getArgument(0) + " " + inv.getArgument(1) + " " + inv.getArgument(2));

        usageRepository = mock(EndpointUsageRepository.class);
        service = new EndpointConfigCatalogServiceImpl(
                repository, usageRepository, Mappers.getMapper(EndpointConfigMapper.class), messageHelper,
                new EndpointCredentialCipher(FAKE_ENCRYPTOR));

        // Khai mới và sửa dùng saveAndFlush để lỗi DB nổ ngay trong service (bắt được), không đợi tới commit.
        when(repository.saveAndFlush(any(ItgEndpoint.class))).thenAnswer(inv -> {
            ItgEndpoint saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(1L);
            }
            return saved;
        });
        when(repository.save(any(ItgEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** Điểm gửi đi hợp lệ tối thiểu. */
    private EndpointConfigDto sendDto() {
        return EndpointConfigDto.builder()
                .code("qlvb_send")
                .name("Gửi văn bản sang QLVB")
                .endpointType("EXTERNAL_SEND")
                .baseUrl("http://qlvb.local")
                .path("/api/documents")
                .httpMethod("post")
                .build();
    }

    private EndpointConfigDto internalDto() {
        return EndpointConfigDto.builder()
                .code("API_WAREHOUSE_LOOKUP")
                .endpointType("INTERNAL_LOOKUP")
                .baseUrl("http://category-service")
                .path("/api/warehouse/lookup")
                .httpMethod("GET")
                .valueField("id")
                .labelField("name")
                .build();
    }

    private ItgEndpoint saved() {
        var captor = org.mockito.ArgumentCaptor.forClass(ItgEndpoint.class);
        verify(repository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("Khai mới")
    class Create {

        @Test
        @DisplayName("Chuẩn hóa mã và phương thức thành chữ HOA, mặc định đang hoạt động")
        void normalizesAndDefaults() {
            service.create(sendDto());

            ItgEndpoint entity = saved();
            assertThat(entity.getCode()).isEqualTo("QLVB_SEND");
            assertThat(entity.getHttpMethod()).isEqualTo("POST");
            assertThat(entity.getActive()).isEqualTo(1);
            assertThat(entity.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("5 cột mới của ITG_ENDPOINT đi được xuống entity — thiếu ánh xạ là khai xong mất dữ liệu")
        void mapsFiveNewColumns() {
            EndpointConfigDto dto = internalDto();
            dto.setCacheTtlSec(300);
            dto.setFilePartName("file");

            service.create(dto);

            ItgEndpoint entity = saved();
            assertThat(entity.getEndpointType()).isEqualTo("INTERNAL_LOOKUP");
            assertThat(entity.getCacheTtlSec()).isEqualTo(300);
            assertThat(entity.getValueField()).isEqualTo("id");
            assertThat(entity.getLabelField()).isEqualTo("name");
            assertThat(entity.getFilePartName()).isEqualTo("file");
        }

        @Test
        @DisplayName("Trùng mã thì báo lỗi nghiệp vụ, không để vỡ UK_ITG_ENDPOINT_1 thành lỗi 500")
        void duplicateCode() {
            when(repository.existsByCode("QLVB_SEND")).thenReturn(true);
            EndpointConfigDto dto = sendDto();

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.validation.code.duplicate");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Thiếu địa chỉ gốc, sai phương thức, sai loại điểm đều bị chặn")
        void rejectsBadInput() {
            EndpointConfigDto noUrl = sendDto();
            noUrl.setBaseUrl("   ");
            assertThatThrownBy(() -> service.create(noUrl))
                    .hasMessageContaining("endpointConfig.validation.baseUrl.required");

            EndpointConfigDto badMethod = sendDto();
            badMethod.setHttpMethod("FETCH");
            assertThatThrownBy(() -> service.create(badMethod))
                    .hasMessageContaining("endpointConfig.validation.httpMethod.invalid");

            // diem-ket-noi.md §4.2: chỉ GET · POST · PUT
            EndpointConfigDto deleteMethod = sendDto();
            deleteMethod.setHttpMethod("DELETE");
            assertThatThrownBy(() -> service.create(deleteMethod))
                    .hasMessageContaining("endpointConfig.validation.httpMethod.invalid");

            EndpointConfigDto badType = sendDto();
            badType.setEndpointType("NOI_BO");
            assertThatThrownBy(() -> service.create(badType))
                    .hasMessageContaining("endpointConfig.validation.endpointType.invalid");

            verify(repository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("Điểm nội bộ")
    class InternalLookup {

        @Test
        @DisplayName("Khai xác thực riêng bị chặn — gọi bằng tài khoản kỹ thuật là mất phân quyền dữ liệu")
        void ownAuthRejected() {
            EndpointConfigDto dto = internalDto();
            dto.setAuthType("BASIC");

            assertThatThrownBy(() -> service.create(dto))
                    .hasMessageContaining("endpointConfig.validation.internal.auth");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Thiếu Trường giá trị hoặc Trường nhãn bị chặn — dropdown không dựng được")
        void valueLabelRequired() {
            EndpointConfigDto missingLabel = internalDto();
            missingLabel.setLabelField(null);

            assertThatThrownBy(() -> service.create(missingLabel))
                    .hasMessageContaining("endpointConfig.validation.internal.fields");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Điểm nội bộ mang BÍ MẬT cũng bị chặn, không chỉ mỗi kiểu xác thực")
        void ownCredentialRejected() {
            EndpointConfigDto dto = internalDto();
            dto.setCredentialEnc("bi-mat");

            assertThatThrownBy(() -> service.create(dto))
                    .hasMessageContaining("endpointConfig.validation.internal.auth");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Điểm LẤY DỮ LIỆU BÊN THỨ 3 cũng bắt buộc cặp trường — thiết kế DB: 'bắt buộc với 2 loại LOOKUP'")
        void externalLookupNeedsValueLabel() {
            EndpointConfigDto dto = sendDto();
            dto.setEndpointType("EXTERNAL_LOOKUP");

            assertThatThrownBy(() -> service.create(dto))
                    .hasMessageContaining("endpointConfig.validation.internal.fields");

            dto.setValueField("id");
            dto.setLabelField("name");
            service.create(dto);
            assertThat(saved().getValueField()).isEqualTo("id");
        }

        @Test
        @DisplayName("Điểm BÊN NGOÀI vẫn được khai xác thực bình thường")
        void externalKeepsAuth() {
            EndpointConfigDto dto = sendDto();
            dto.setAuthType("basic");
            dto.setAuthUsername("svc_qlvb");

            service.create(dto);

            assertThat(saved().getAuthType()).isEqualTo("BASIC");
        }

        @Test
        @DisplayName("PM-637: khai mới Bearer với bí mật 'abc123' — CREDENTIAL_ENC lưu bản mã, response không trả bí mật")
        void createEncryptsSecret() {
            EndpointConfigDto dto = sendDto();
            dto.setCode("TEST_SEC_01");
            dto.setAuthType("BEARER");
            dto.setCredentialEnc("abc123");

            EndpointConfigDto result = service.create(dto);

            assertThat(saved().getCredentialEnc())
                    .isEqualTo("ENC(v2:321cba)")
                    .doesNotContain("abc123");
            assertThat(result.getCredentialEnc()).isNull();
        }

        @Test
        @DisplayName("PM-637: không nhập bí mật thì lưu NULL, không lưu chuỗi trắng")
        void createBlankSecretStoresNull() {
            EndpointConfigDto dto = sendDto();
            dto.setCredentialEnc("   ");

            service.create(dto);

            assertThat(saved().getCredentialEnc()).isNull();
        }

        @Test
        @DisplayName("PM-637: bản mã vượt 2000 byte của cột thì báo lỗi nghiệp vụ, không để ORA-12899")
        void encryptedTooLongRejected() {
            // Bộ mã hoá giả nở gấp đôi: bản rõ 1400 byte lọt kiểm bản rõ, bản mã > 2000 → chặn.
            MessageHelper messageHelper = mock(MessageHelper.class);
            when(messageHelper.getMessage(anyString(), any(), any()))
                    .thenAnswer(inv -> inv.getArgument(0) + " " + inv.getArgument(1) + " " + inv.getArgument(2));
            EndpointConfigCatalogServiceImpl inflating = new EndpointConfigCatalogServiceImpl(
                    repository, usageRepository, Mappers.getMapper(EndpointConfigMapper.class), messageHelper,
                    new EndpointCredentialCipher(m -> "v2:" + m + m));
            EndpointConfigDto dto = sendDto();
            dto.setCredentialEnc("x".repeat(1400));

            assertThatThrownBy(() -> inflating.create(dto))
                    .hasMessageContaining("endpointConfig.validation.maxLength")
                    .hasMessageContaining("2000");
            verify(repository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("Cập nhật")
    class Update {

        private ItgEndpoint existing() {
            ItgEndpoint entity = ItgEndpoint.builder()
                    .id(7L)
                    .code("QLVB_SEND")
                    .endpointType("EXTERNAL_SEND")
                    .baseUrl("http://qlvb.local")
                    .httpMethod("POST")
                    .credentialEnc("BI_MAT_CU")
                    .active(1)
                    .build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            return entity;
        }

        @Test
        @DisplayName("Đổi mã bị BÁO LỖI, không lặng lẽ bỏ qua: chỗ khác trỏ vào bằng CODE, không phải khóa ngoại")
        void codeIsImmutable() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setCode("MA_MOI");

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.validation.code.immutable");
            assertThat(entity.getCode()).isEqualTo("QLVB_SEND");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Gửi đúng mã cũ (màn hình luôn gửi kèm) thì sửa bình thường")
        void sameCodePasses() {
            existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setName("Tên mới");

            assertThat(service.update(dto).getName()).isEqualTo("Tên mới");
        }

        @Test
        @DisplayName("Không gửi bí mật thì GIỮ bí mật cũ — màn hình không đọc được nó để gửi lại")
        void keepsSecretWhenBlank() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setCredentialEnc("   ");

            service.update(dto);

            assertThat(entity.getCredentialEnc()).isEqualTo("BI_MAT_CU");
        }

        @Test
        @DisplayName("Gửi bí mật mới thì thay bí mật cũ")
        void replacesSecretWhenProvided() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setCredentialEnc("BI_MAT_MOI");

            service.update(dto);

            assertThat(entity.getCredentialEnc()).isEqualTo("ENC(v2:IOM_TAM_IB)");
        }

        @Test
        @DisplayName("PM-637: bí mật mới khi sửa được MÃ HOÁ, không ghi plaintext")
        void updateEncryptsSecret() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setAuthType("BEARER");
            dto.setCredentialEnc("abc123");

            EndpointConfigDto result = service.update(dto);

            assertThat(entity.getCredentialEnc()).startsWith("ENC(v2:").doesNotContain("abc123");
            assertThat(result.getCredentialEnc()).isNull();
        }

        @Test
        @DisplayName("Đổi điểm bên ngoài sang NỘI BỘ thì XÓA bí mật cũ còn trong DB")
        void switchToInternalClearsSecret() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setEndpointType("INTERNAL_LOOKUP");
            dto.setValueField("id");
            dto.setLabelField("name");

            service.update(dto);

            assertThat(entity.getCredentialEnc()).isNull();
        }

        @Test
        @DisplayName("Điểm Hết hiệu lực chỉ còn Xem: gọi Sửa thẳng API cũng bị chặn")
        void inactiveIsReadOnly() {
            ItgEndpoint entity = existing();
            entity.setActive(0);
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setName("Tên mới");

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.validation.inactive.readonly");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Chuyển Hết hiệu lực qua form Sửa khi đang được trỏ tới: chặn như nút Xóa")
        void deactivateViaEditBlockedWhenInUse() {
            existing();
            when(usageRepository.findDocTypeLookupUsage("QLVB_SEND"))
                    .thenReturn(List.of(new EndpointUsageRes("DOC_TYPE_LOOKUP", "BBBGK", "Biên bản bàn giao kho")));
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setActive(0);

            assertThatThrownBy(() -> service.update(dto))
                    .hasMessageContaining("endpointConfig.validation.inUse");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Chuyển Hết hiệu lực qua form Sửa khi chưa ai dùng: cho phép")
        void deactivateViaEditWhenUnused() {
            ItgEndpoint entity = existing();
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setActive(0);

            service.update(dto);

            assertThat(entity.getActive()).isZero();
        }

        @Test
        @DisplayName("Thiếu ID thì báo lỗi, không đụng vào DB")
        void idRequired() {
            assertThatThrownBy(() -> service.update(sendDto()))
                    .hasMessageContaining("endpointConfig.validation.id.required");
            verify(repository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("Đọc dữ liệu")
    class Read {

        @Test
        @DisplayName("Chi tiết và tìm kiếm KHÔNG trả bí mật ra ngoài")
        void neverLeaksSecret() {
            ItgEndpoint entity = ItgEndpoint.builder()
                    .id(7L).code("QLVB_SEND").endpointType("EXTERNAL_SEND")
                    .baseUrl("http://qlvb.local").httpMethod("POST")
                    .credentialEnc("BI_MAT").active(1).build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            Page<ItgEndpoint> page = new PageImpl<>(List.of(entity), Pageable.ofSize(10), 1);
            when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

            assertThat(service.getById(7L).getCredentialEnc()).isNull();

            PageableResponse<EndpointConfigDto> result =
                    service.search(new SearchRequest<EndpointConfigFilterRequest>());
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getCredentialEnc()).isNull();
            assertThat(result.getContent().get(0).getCode()).isEqualTo("QLVB_SEND");
        }

        @Test
        @DisplayName("Không tìm thấy thì báo lỗi nghiệp vụ kèm ID")
        void notFound() {
            when(repository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getById(99L))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.notFound");
        }

        @Test
        @DisplayName("Nguồn dropdown chỉ lấy điểm đang hoạt động, sắp theo mã")
        void activeOnly() {
            when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());

            service.getActive("INTERNAL_LOOKUP");

            verify(repository).findAll(any(Specification.class), any(Sort.class));
        }
    }

    @Nested
    @DisplayName("Dùng ở")
    class UsedBy {

        private ItgEndpoint stored() {
            ItgEndpoint entity = ItgEndpoint.builder()
                    .id(7L).code("API_WAREHOUSE_LOOKUP").endpointType("INTERNAL_LOOKUP")
                    .baseUrl("http://category-service").httpMethod("GET").active(1).build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            return entity;
        }

        @Test
        @DisplayName("Gộp đủ 4 nguồn trỏ vào một điểm: khóa trường, trường chứng từ, lưới, lấy dữ liệu")
        void mergesFourSources() {
            stored();
            when(usageRepository.findFieldKeyUsage("API_WAREHOUSE_LOOKUP"))
                    .thenReturn(List.of(new EndpointUsageRes("FIELD_KEY", "warehouseId", "Kho")));
            when(usageRepository.findDocTypeFieldUsage("API_WAREHOUSE_LOOKUP"))
                    .thenReturn(List.of(new EndpointUsageRes("DOC_TYPE_FIELD", "PNK", "Phiếu nhập kho")));
            when(usageRepository.findDocTypeGridUsage("API_WAREHOUSE_LOOKUP"))
                    .thenReturn(List.of(new EndpointUsageRes("DOC_TYPE_GRID", "PNK", "Chi tiết hàng")));
            when(usageRepository.findDocTypeLookupUsage("API_WAREHOUSE_LOOKUP"))
                    .thenReturn(List.of(new EndpointUsageRes("DOC_TYPE_LOOKUP", "PXK", "Phiếu xuất kho")));

            List<EndpointUsageRes> usages = service.getUsedBy(7L);

            assertThat(usages).hasSize(4);
            assertThat(usages).extracting(EndpointUsageRes::getUsageType)
                    .containsExactly("FIELD_KEY", "DOC_TYPE_FIELD", "DOC_TYPE_GRID", "DOC_TYPE_LOOKUP");
        }

        @Test
        @DisplayName("Danh sách: cộng số chỗ dùng của cả 4 nguồn, điểm chưa ai dùng thì ra 0 chứ không null")
        void countsAcrossSources() {
            ItgEndpoint used = ItgEndpoint.builder().id(1L).code("API_WAREHOUSE_LOOKUP")
                    .endpointType("INTERNAL_LOOKUP").baseUrl("http://x").httpMethod("GET").active(1).build();
            ItgEndpoint unused = ItgEndpoint.builder().id(2L).code("QLVB_SEND")
                    .endpointType("EXTERNAL_SEND").baseUrl("http://y").httpMethod("POST").active(1).build();
            when(repository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(used, unused), Pageable.ofSize(10), 2));
            when(usageRepository.countFieldKeyUsage(any()))
                    .thenReturn(List.<Object[]>of(new Object[] { "API_WAREHOUSE_LOOKUP", 2L }));
            when(usageRepository.countDocTypeFieldUsage(any()))
                    .thenReturn(List.<Object[]>of(new Object[] { "API_WAREHOUSE_LOOKUP", 3L }));
            when(usageRepository.countDocTypeGridUsage(any())).thenReturn(List.of());
            when(usageRepository.countDocTypeLookupUsage(any()))
                    .thenReturn(List.<Object[]>of(new Object[] { "API_WAREHOUSE_LOOKUP", 1L }));

            List<EndpointConfigDto> content =
                    service.search(new SearchRequest<EndpointConfigFilterRequest>()).getContent();

            assertThat(content.get(0).getUsedByCount()).isEqualTo(6L);
            assertThat(content.get(1).getUsedByCount()).isZero();
        }

        @Test
        @DisplayName("Trang rỗng thì KHÔNG bắn câu đếm — 'in ()' là lỗi cú pháp trên Oracle")
        void emptyPageSkipsCountQueries() {
            when(repository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(), Pageable.ofSize(10), 0));

            service.search(new SearchRequest<EndpointConfigFilterRequest>());

            verify(usageRepository, never()).countFieldKeyUsage(any());
        }
    }

    @Test
    @DisplayName("Dòng tổng: đếm cả danh mục, bên thứ 3 = tổng trừ nội bộ (gồm cả LOOKUP lẫn SEND)")
    void summaryCountsWholeCatalog() {
        when(repository.count()).thenReturn(6L);
        when(repository.count(any(Specification.class))).thenReturn(4L);

        var summary = service.getSummary();

        assertThat(summary.getTotal()).isEqualTo(6L);
        assertThat(summary.getInternal()).isEqualTo(4L);
        assertThat(summary.getExternal()).isEqualTo(2L);
    }

    /**
     * Cột ITG_ENDPOINT khai {@code VARCHAR2(n)} KHÔNG kèm CHAR → Oracle tính theo BYTE (đã đo trên
     * DB DEV: {@code CHAR_USED = 'B'}). Chữ có dấu tiếng Việt chiếm 2–3 byte nên chỉ đếm ký tự là
     * vẫn vỡ ORA-12899 — và câu lỗi Oracle kèm cả câu INSERT sẽ lộ ra toast.
     */
    @Nested
    @DisplayName("Độ dài và khoảng giá trị — báo tiếng Việt trước khi chạm DB")
    class ColumnLimits {

        /** Mỗi trường: đúng giới hạn thì qua, vượt 1 byte thì bị chặn kèm nhãn trường, không xuống DB. */
        private void assertByteLimit(String fieldLabelKey, int max, EndpointConfigDto base,
                                     BiConsumer<EndpointConfigDto, String> setter) {
            setter.accept(base, "x".repeat(max));
            assertThatCode(() -> service.create(base)).doesNotThrowAnyException();

            reset(repository);
            when(repository.saveAndFlush(any(ItgEndpoint.class))).thenAnswer(inv -> inv.getArgument(0));
            setter.accept(base, "x".repeat(max + 1));
            assertThatThrownBy(() -> service.create(base))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.validation.maxLength")
                    .hasMessageContaining(fieldLabelKey)
                    .hasMessageContaining(String.valueOf(max));
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Mã 100 · Tên gọi 500 · Địa chỉ gốc 1000 · Đường dẫn 2000 (4 ô tester đã gặp ORA-12899/01461)")
        void reportedTextColumns() {
            assertByteLimit("endpointConfig.field.code", 100, sendDto(), EndpointConfigDto::setCode);
            assertByteLimit("endpointConfig.field.name", 500, sendDto(), EndpointConfigDto::setName);
            assertByteLimit("endpointConfig.field.baseUrl", 1000, sendDto(), EndpointConfigDto::setBaseUrl);
            assertByteLimit("endpointConfig.field.path", 2000, sendDto(), EndpointConfigDto::setPath);
        }

        @Test
        @DisplayName("Khóa làm giá trị 60 · Khóa làm nhãn 60")
        void lookupFields() {
            assertByteLimit("endpointConfig.field.valueField", 60, internalDto(), EndpointConfigDto::setValueField);
            assertByteLimit("endpointConfig.field.labelField", 60, internalDto(), EndpointConfigDto::setLabelField);
        }

        @Test
        @DisplayName("Tài khoản 200 · Tên header 100 · Bí mật 1400 (bản rõ) · Kiểu xác thực 20 · Content-Type 100 · Tên phần tệp 100")
        void otherTextColumns() {
            assertByteLimit("endpointConfig.field.authUsername", 200, sendDto(), EndpointConfigDto::setAuthUsername);
            assertByteLimit("endpointConfig.field.apiKeyHeader", 100, sendDto(), EndpointConfigDto::setApiKeyHeader);
            // Bản RÕ 1400: cột 2000 giữ bản mã ENC(v2:...) dài hơn bản rõ (PM-637).
            assertByteLimit("endpointConfig.field.credential", 1400, sendDto(), EndpointConfigDto::setCredentialEnc);
            assertByteLimit("endpointConfig.field.authType", 20, sendDto(), EndpointConfigDto::setAuthType);
            assertByteLimit("endpointConfig.field.contentType", 100, sendDto(), EndpointConfigDto::setContentType);
            assertByteLimit("endpointConfig.field.filePartName", 100, sendDto(), EndpointConfigDto::setFilePartName);
        }

        @Test
        @DisplayName("Đếm BYTE chứ không đếm ký tự: 167 chữ 'ệ' = 167 ký tự nhưng 501 byte → vượt NAME VARCHAR2(500)")
        void countsBytesNotCharacters() {
            EndpointConfigDto fits = sendDto();
            fits.setName("ệ".repeat(166)); // 498 byte
            assertThatCode(() -> service.create(fits)).doesNotThrowAnyException();

            EndpointConfigDto tooLong = sendDto();
            tooLong.setName("ệ".repeat(167)); // 501 byte, mới 167 ký tự
            assertThatThrownBy(() -> service.create(tooLong))
                    .hasMessageContaining("endpointConfig.validation.maxLength")
                    .hasMessageContaining("endpointConfig.field.name");
        }

        @Test
        @DisplayName("Số lần thử lại phải 0–99999 (NUMBER(5)); 999999 từng vỡ ORA-01438")
        void retryRange() {
            for (int ok : new int[] { 0, 99_999 }) {
                EndpointConfigDto dto = sendDto();
                dto.setRetry(ok);
                assertThatCode(() -> service.create(dto)).doesNotThrowAnyException();
            }
            for (int bad : new int[] { -1, 100_000, 999_999 }) {
                EndpointConfigDto dto = sendDto();
                dto.setRetry(bad);
                assertThatThrownBy(() -> service.create(dto))
                        .isInstanceOf(ValidationException.class)
                        .hasMessage("endpointConfig.validation.retry.range");
            }
        }

        @Test
        @DisplayName("Cache phải 0–999999 (NUMBER(6)); 1234567 từng vỡ ORA-01438")
        void cacheRange() {
            for (int ok : new int[] { 0, 999_999 }) {
                EndpointConfigDto dto = internalDto();
                dto.setCacheTtlSec(ok);
                assertThatCode(() -> service.create(dto)).doesNotThrowAnyException();
            }
            for (int bad : new int[] { -5, 1_000_000, 1_234_567 }) {
                EndpointConfigDto dto = internalDto();
                dto.setCacheTtlSec(bad);
                assertThatThrownBy(() -> service.create(dto))
                        .isInstanceOf(ValidationException.class)
                        .hasMessage("endpointConfig.validation.cacheTtl.range");
            }
        }

        @Test
        @DisplayName("Trạng thái chỉ nhận 0 hoặc 1 — DB có CK_ITG_ENDPOINT_2, gửi 2 sẽ lộ tên ràng buộc")
        void activeMustBeZeroOrOne() {
            EndpointConfigDto dto = sendDto();
            dto.setActive(2);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("endpointConfig.validation.active.invalid");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Sửa cũng kiểm giới hạn như khai mới")
        void updateChecksLimitsToo() {
            ItgEndpoint entity = ItgEndpoint.builder().id(7L).code("QLVB_SEND").endpointType("EXTERNAL_SEND")
                    .baseUrl("http://qlvb.local").httpMethod("POST").active(1).build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);
            dto.setName("x".repeat(501));

            assertThatThrownBy(() -> service.update(dto))
                    .hasMessageContaining("endpointConfig.validation.maxLength");
            verify(repository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("Lỗi DB lọt qua kiểm tra — thông báo chung, không lộ SQL")
    class DatabaseFailure {

        private static final String ORACLE_MESSAGE = "could not execute batch [ORA-12899: value too large for column "
                + "\"DTNN_BUSINESS\".\"ITG_ENDPOINT\".\"CODE\" (actual: 101, maximum: 100)] "
                + "[insert into itg_endpoint (credential_enc, api_key_header) values (?,?)]";

        @Test
        @DisplayName("Khai mới: lỗi DB đổi thành câu chung tiếng Việt, không chứa ORA- / insert / tên cột")
        void createHidesSql() {
            when(repository.saveAndFlush(any(ItgEndpoint.class)))
                    .thenThrow(new DataIntegrityViolationException(ORACLE_MESSAGE));
            EndpointConfigDto dto = sendDto();

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("endpointConfig.save.failed")
                    .hasMessageNotContaining("ORA-")
                    .hasMessageNotContaining("insert")
                    .hasMessageNotContaining("credential_enc");
        }

        @Test
        @DisplayName("Sửa: cùng cách xử lý")
        void updateHidesSql() {
            ItgEndpoint entity = ItgEndpoint.builder().id(7L).code("QLVB_SEND").endpointType("EXTERNAL_SEND")
                    .baseUrl("http://qlvb.local").httpMethod("POST").active(1).build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            when(repository.saveAndFlush(any(ItgEndpoint.class)))
                    .thenThrow(new DataIntegrityViolationException(ORACLE_MESSAGE));
            EndpointConfigDto dto = sendDto();
            dto.setId(7L);

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("endpointConfig.save.failed");
        }
    }

    @Nested
    @DisplayName("Xóa mềm")
    class Deactivate {

        private ItgEndpoint stored() {
            ItgEndpoint entity = ItgEndpoint.builder().id(7L).code("API_WAREHOUSE_LOOKUP").active(1).build();
            when(repository.findById(7L)).thenReturn(Optional.of(entity));
            return entity;
        }

        @Test
        @DisplayName("Xóa là chuyển Hết hiệu lực, không xóa cứng — trả mã để báo \"Đã xoá {mã}\"")
        void deactivateKeepsRow() {
            ItgEndpoint entity = stored();

            assertThat(service.deactivate(7L)).isEqualTo("API_WAREHOUSE_LOOKUP");

            assertThat(entity.getActive()).isZero();
            verify(repository).save(entity);
        }

        @Test
        @DisplayName("Đang được trỏ tới thì chặn, liệt kê tối đa 4 nơi rồi '…'")
        void blockedWhenInUse() {
            ItgEndpoint entity = stored();
            when(usageRepository.findFieldKeyUsage("API_WAREHOUSE_LOOKUP")).thenReturn(List.of(
                    new EndpointUsageRes("FIELD_KEY", "WAREHOUSE_ID", "Điểm kho"),
                    new EndpointUsageRes("FIELD_KEY", "STOREHOUSE_ID", "Kho")));
            when(usageRepository.findDocTypeFieldUsage("API_WAREHOUSE_LOOKUP")).thenReturn(List.of(
                    new EndpointUsageRes("DOC_TYPE_FIELD", "BBBGK", "Biên bản bàn giao kho"),
                    new EndpointUsageRes("DOC_TYPE_FIELD", "BBNTBQ", "Biên bản nghiệm thu bảo quản")));
            // Cùng chứng từ ở lưới: không lặp lại trong thông báo
            when(usageRepository.findDocTypeGridUsage("API_WAREHOUSE_LOOKUP")).thenReturn(List.of(
                    new EndpointUsageRes("DOC_TYPE_GRID", "BBBGK", "Nội dung bàn giao")));
            when(usageRepository.findDocTypeLookupUsage("API_WAREHOUSE_LOOKUP")).thenReturn(List.of(
                    new EndpointUsageRes("DOC_TYPE_LOOKUP", "PKTCL", "Phiếu kiểm tra chất lượng")));

            assertThatThrownBy(() -> service.deactivate(7L))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining("endpointConfig.validation.inUse")
                    .hasMessageContaining("endpointConfig.usage.fieldKey WAREHOUSE_ID")
                    .hasMessageContaining("endpointConfig.usage.docType BBNTBQ")
                    .hasMessageNotContaining("PKTCL")
                    .hasMessageEndingWith(" …");
            assertThat(entity.getActive()).isEqualTo(1);
            verify(repository, never()).save(any());
        }
    }
}
