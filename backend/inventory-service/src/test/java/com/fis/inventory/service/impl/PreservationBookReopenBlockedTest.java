package com.fis.inventory.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.file.document.pdf.PdfConverter;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.model.request.PreservationBookFilterRequest;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cờ CHỈ ĐỌC {@code reopenBlocked} của Sổ theo dõi bảo quản: FE ẨN nút "Mở lại sổ" khi sổ Đã đóng mà đã có sổ hiệu lực khác
 * cho cùng lô/ngăn/kho + mặt hàng (So-bao-quan.md dòng 49 và 147).
 *
 * <p>Mockito thuần, không dựng Spring/DB. Định nghĩa "có sổ hiệu lực khác" nằm trong câu JPQL của
 * {@code PreservationBookRepository.existsActiveOther} (không chạy ở đây); test này kiểm phần của service: chỉ hỏi với sổ
 * Đã đóng, hỏi đúng (id, kho, hàng) và đặt cờ đúng TỪNG dòng.</p>
 */
class PreservationBookReopenBlockedTest {

    private PreservationBookRepository bookRepository;
    private PreservationBookServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        PreservationBookMapper mapper = mock(PreservationBookMapper.class);
        service = new PreservationBookServiceImpl(
                bookRepository,
                mock(PreservationLogRepository.class),
                mock(WarehouseRepository.class),
                mock(GoodsCategoryRepository.class),
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mapper,
                mock(MessageHelper.class),
                mock(GoodsRepository.class),
                mock(DocNoGenerator.class),
                mock(DocSignatureRepository.class),
                mock(PreservationBookApprovalFlow.class),
                mock(PreservationBookDocumentService.class),
                mock(PdfConverter.class),
                TestCatalogs.preservationDocConfig());
        // Mapper giả chép đúng các trường mà enrich + cờ đọc: id, kho, hàng, trạng thái duyệt, trạng thái sổ (như MapStruct).
        when(mapper.toDto(any(PreservationBook.class))).thenAnswer(call -> toDto(call.getArgument(0)));
        when(mapper.toDtos(anyList())).thenAnswer(call -> ((List<PreservationBook>) call.getArgument(0)).stream()
                .map(this::toDto).toList());
    }

    private PreservationBookDto toDto(PreservationBook entity) {
        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(entity.getBookId());
        dto.setBookNo(entity.getBookNo());
        dto.setWarehouseId(entity.getWarehouseId());
        dto.setGoodsId(entity.getGoodsId());
        dto.setApprovalStatus(entity.getApprovalStatus());
        dto.setLogStatus(entity.getLogStatus());
        return dto;
    }

    /** Sổ trong "DB" giả: tìm được theo id (màn chi tiết) và đưa được vào một trang danh sách. */
    private PreservationBook book(Long id, String approvalStatus, String logStatus, Long warehouseId, Long goodsId) {
        PreservationBook entity = new PreservationBook();
        entity.setBookId(id);
        entity.setBookNo("STD-000" + id);
        entity.setApprovalStatus(approvalStatus);
        entity.setLogStatus(logStatus);
        entity.setWarehouseId(warehouseId);
        entity.setGoodsId(goodsId);
        when(bookRepository.findById(id)).thenReturn(Optional.of(entity));
        return entity;
    }

    /** Một trang danh sách gồm đúng các sổ truyền vào (giữ thứ tự). */
    private PageableResponse<PreservationBookDto> search(PreservationBook... books) {
        when(bookRepository.findAll(ArgumentMatchers.<Specification<PreservationBook>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(books)));
        return service.search(new SearchRequest<PreservationBookFilterRequest>());
    }

    @Test
    @DisplayName("Chi tiết sổ Đã đóng mà đã có sổ hiệu lực khác cho cùng lô/ngăn/kho + mặt hàng: reopenBlocked = true")
    void getById_closedWithActiveOther_isReopenBlocked() {
        book(7L, "DaDuyet", "da-dong", 40L, 22L);
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(true);

        assertThat(service.getById(7L).isReopenBlocked()).isTrue();
    }

    @Test
    @DisplayName("Danh sách: sổ Đã đóng mà đã có sổ hiệu lực khác cho cùng lô/ngăn/kho + mặt hàng: reopenBlocked = true")
    void search_closedWithActiveOther_isReopenBlocked() {
        PreservationBook closed = book(7L, "DaDuyet", "da-dong", 40L, 22L);
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(true);

        assertThat(search(closed).getContent())
                .extracting(PreservationBookDto::isReopenBlocked)
                .containsExactly(true);
    }

    @Test
    @DisplayName("Sổ Đã mở (da-mo): reopenBlocked = false và KHÔNG hỏi repository — chỉ sổ Đã đóng mới cần kiểm")
    void getById_openBook_isNotBlocked_andNeverQueried() {
        book(7L, "DaDuyet", "da-mo", 40L, 22L);
        // Có sổ hiệu lực khác (đúng trường hợp chặn Mở lại), nhưng sổ này đang mở nên không có gì để "mở lại" mà chặn.
        when(bookRepository.existsActiveOther(any(), any(), any())).thenReturn(true);

        assertThat(service.getById(7L).isReopenBlocked()).isFalse();
        verify(bookRepository, never()).existsActiveOther(any(), any(), any());
    }

    @Test
    @DisplayName("Sổ Đã đóng mà KHÔNG còn sổ hiệu lực nào khác: reopenBlocked = false (nút Mở lại sổ vẫn hiện), và có hỏi đúng (id, kho, hàng)")
    void getById_closedWithoutActiveOther_isNotBlocked() {
        book(7L, "DaDuyet", "da-dong", 40L, 22L);
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(false);

        assertThat(service.getById(7L).isReopenBlocked()).isFalse();
        verify(bookRepository).existsActiveOther(7L, 40L, 22L);
    }

    @Test
    @DisplayName("Sổ chưa mở (Dự thảo / Chờ duyệt / Từ chối, kể cả sổ cũ chưa có cột trạng thái) hoặc sổ cũ Đã duyệt: false và KHÔNG hỏi repository")
    void getById_notClosedBooks_areNeverBlocked() {
        // {trạng thái duyệt, LOG_STATUS lưu trong DB}: sổ lập trước 30/09 chưa có LOG_STATUS (null) — service suy theo trạng thái duyệt
        // (Đã duyệt = Đã mở, còn lại = Chưa mở), nên cả 5 dòng đều KHÔNG phải sổ Đã đóng.
        String[][] notClosed = {
                {"DuThao", "chua-mo"},
                {"DuThao", null},
                {"ChoDuyet", "chua-mo"},
                {"TuChoi", "chua-mo"},
                {"DaDuyet", null},
        };
        when(bookRepository.existsActiveOther(any(), any(), any())).thenReturn(true);

        for (String[] row : notClosed) {
            book(7L, row[0], row[1], 40L, 22L);

            assertThat(service.getById(7L).isReopenBlocked()).as("%s / %s", row[0], row[1]).isFalse();
        }
        verify(bookRepository, never()).existsActiveOther(any(), any(), any());
    }

    @Test
    @DisplayName("Câu hỏi \"còn sổ hiệu lực khác?\" chạy BỎ enforce phân quyền dữ liệu như reopen: sổ của người khác bị lọc mất thì cờ sai")
    void reopenBlocked_isQueriedOutsideDataScope() {
        book(7L, "DaDuyet", "da-dong", 40L, 22L);
        AtomicBoolean bypassedDuringQuery = new AtomicBoolean(false);
        // Chỉ đo cờ bypass THẬT của DataScopeContext (ThreadLocal) tại lúc service gọi repository.
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenAnswer(call -> {
            bypassedDuringQuery.set(DataScopeContext.isBypassed());
            return true;
        });

        service.getById(7L);

        assertThat(bypassedDuringQuery).isTrue();
    }

    @Test
    @DisplayName("Trang danh sách lẫn lộn: mỗi dòng một cờ riêng, chỉ sổ Đã đóng mới bị hỏi")
    void search_mixedPage_flagsEachRowIndividually() {
        PreservationBook blocked = book(1L, "DaDuyet", "da-dong", 40L, 22L);
        PreservationBook free = book(2L, "DaDuyet", "da-dong", 41L, 23L);
        PreservationBook open = book(3L, "DaDuyet", "da-mo", 42L, 24L);
        when(bookRepository.existsActiveOther(1L, 40L, 22L)).thenReturn(true);
        when(bookRepository.existsActiveOther(2L, 41L, 23L)).thenReturn(false);
        // Câu trả lời true cho sổ đang mở: hỏi nhầm sổ này thì cờ của nó lật sang true và test đỏ.
        when(bookRepository.existsActiveOther(3L, 42L, 24L)).thenReturn(true);

        PageableResponse<PreservationBookDto> page = search(blocked, free, open);

        assertThat(page.getContent())
                .extracting(PreservationBookDto::getId, PreservationBookDto::isReopenBlocked)
                .containsExactly(tuple(1L, true), tuple(2L, false), tuple(3L, false));
        verify(bookRepository, never()).existsActiveOther(3L, 42L, 24L);
        verify(bookRepository, times(2)).existsActiveOther(any(), any(), any());
    }

    @Test
    @DisplayName("Đóng sổ trả bản ghi đọc lại: sổ vừa đóng mà đã có sổ hiệu lực khác thì FE nhận ngay reopenBlocked = true")
    void close_returnsFreshReopenBlockedFlag() {
        book(7L, "DaDuyet", "da-mo", 40L, 22L);
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(true);

        PreservationBookDto result = service.close(7L);

        assertThat(result.getLogStatus()).isEqualTo("0");
        assertThat(result.isReopenBlocked()).isTrue();
    }

    @Test
    @DisplayName("Xuất Excel danh sách (dùng chung enrich) KHÔNG tính cờ reopenBlocked — không thêm truy vấn cho hàng nghìn dòng")
    void exportList_doesNotComputeReopenBlocked() {
        PreservationBook closed = book(7L, "DaDuyet", "da-dong", 40L, 22L);
        when(bookRepository.findAll(ArgumentMatchers.<Specification<PreservationBook>>any(), any(Sort.class)))
                .thenReturn(List.of(closed));
        when(bookRepository.existsActiveOther(any(), any(), any())).thenReturn(true);

        service.exportList(new SearchRequest<PreservationBookFilterRequest>());

        verify(bookRepository, never()).existsActiveOther(any(), any(), any());
    }

    @Test
    @DisplayName("JSON trả cho FE có thuộc tính tên đúng \"reopenBlocked\" (Lombok boolean → isReopenBlocked), luôn có mặt kể cả khi false")
    void json_exposesReopenBlockedUnderThatName() {
        // findAndRegisterModules: DTO có LocalDate/LocalDateTime nên ObjectMapper trần cần module java.time.
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        PreservationBookDto blocked = new PreservationBookDto();
        blocked.setReopenBlocked(true);

        JsonNode withFlag = json.valueToTree(blocked);
        JsonNode byDefault = json.valueToTree(new PreservationBookDto());

        assertThat(withFlag.has("reopenBlocked")).isTrue();
        assertThat(withFlag.get("reopenBlocked").asBoolean()).isTrue();
        assertThat(byDefault.has("reopenBlocked")).isTrue();
        assertThat(byDefault.get("reopenBlocked").asBoolean()).isFalse();
    }
}
