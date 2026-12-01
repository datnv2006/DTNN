package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.dto.InboxItemDto;
import com.fis.notify.model.request.NotifySendLogFilterRequest;
import com.fis.notify.repository.mongo.NotifySendLogRepository;
import com.fis.notify.service.impl.NotifySendLogQueryServiceImpl;

/**
 * Canh giữ phần tra cứu. Bốn nhóm hành vi, tất cả đều vỡ IM LẶNG:
 *
 * <ol>
 *   <li><b>Query dựng ra đúng hình dạng.</b> {@code build()} đặt điều kiện của client vào MỘT
 *       phần tử {@code $and}, còn {@code inbox()} gọi tiếp {@code .and("recipient")} trên CÙNG
 *       đối tượng {@code Criteria}. Cách ghép đó chỉ đúng vì không trùng khoá — nhấc một filter
 *       ra khỏi {@code $and} là {@code InvalidMongoDbApiUsageException}, và <b>không có tín hiệu
 *       nào lúc biên dịch</b>.</li>
 *   <li><b>Hộp thư không đọc được của người khác.</b> {@code recipient}/{@code channelCode} do
 *       client gửi phải bị BỎ, không phải cộng thêm.</li>
 *   <li><b>Phân trang ổn định.</b> Thiếu tie-break {@code _id} là trang 2 lặp/bỏ dòng của trang 1.</li>
 *   <li><b>Hộp thư không rò dữ liệu vận hành.</b> {@code errorMessage} / {@code providerResponse}
 *       / {@code variables} không được ra tới người nhận.</li>
 * </ol>
 *
 * @since 2026-09-10
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifySendLogQueryServiceImplTest {

    private static final String ME = "hanx4";
    /** App WEB đang hỏi hộp thư: phục vụ DOC + REPORT, địa chỉ gốc 8095. */
    private static final NotifyClientAppRouter.WebApp APP = new NotifyClientAppRouter.WebApp(
            new NotifyClientAppRouter.Route("DTNN_WEB", "Web", "WEB", "http://10.15.24.72:8095", null, null),
            java.util.Set.of("DOC", "REPORT"));

    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private NotifySendLogRepository repository;

    private NotifySendLogQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NotifySendLogQueryServiceImpl(mongoTemplate, repository);
        when(mongoTemplate.count(any(Query.class), eq(NotifySendLog.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(NotifySendLog.class))).thenReturn(List.of());
    }

    // region 1-2. Hình dạng query + phân quyền hộp thư

    @Test
    @DisplayName("inbox: recipient/channelCode của CLIENT bị bỏ, thay bằng người đang đăng nhập")
    void inbox_bo_recipient_cua_client() {
        NotifySendLogFilterRequest f = new NotifySendLogFilterRequest();
        // Kẻ tấn công sửa body để đọc hộp thư người khác.
        f.setRecipient("nguoi.khac");
        f.setChannelCode("EMAIL");
        f.setEventCode("IMPORT_APPROVED");

        service.inbox(searchRequest(f), ME, APP);

        String query = capturedQuery().getQueryObject().toJson();
        assertThat(query)
                .as("phải khoá theo người đang đăng nhập")
                .contains(ME)
                .as("KHÔNG được còn dấu vết recipient do client gửi")
                .doesNotContain("nguoi.khac")
                .as("kênh bị ép về WEB, không phải EMAIL do client chọn")
                .contains("WEB")
                .doesNotContain("EMAIL")
                .as("filter hợp lệ khác vẫn phải được giữ")
                .contains("IMPORT_APPROVED");
    }

    @Test
    @DisplayName("inbox: ghép andOperator + and() KHÔNG ném — hình dạng query đúng như thiết kế")
    void inbox_ghep_criteria_khong_nem() {
        NotifySendLogFilterRequest f = new NotifySendLogFilterRequest();
        f.setEventCode("E1");
        f.setStatus("SENT");
        f.setKeyword("phieu nhap");
        f.setCreatedFrom(Instant.parse("2026-09-01T00:00:00Z"));
        f.setCreatedTo(Instant.parse("2026-09-30T00:00:00Z"));

        // Chính lời gọi này là phép thử: `.and()` sau `andOperator()` mà trùng khoá thì ném
        // InvalidMongoDbApiUsageException lúc CHẠY, không có cảnh báo lúc biên dịch.
        service.inbox(searchRequest(f), ME, APP);

        // KHÔNG dùng toJson() ở đây: query có Instant, mà codec mặc định của BSON không biết
        // serialise java.time.Instant -> CodecConfigurationException, test đỏ vì lý do sai.
        // Kiểm bằng khoá của Document là đủ cho điều đang canh (hình dạng, không phải giá trị).
        org.bson.Document q = capturedQuery().getQueryObject();
        assertThat(q).containsKeys("$and", "recipient", "channelCode")
                .containsEntry("recipient", ME).containsEntry("channelCode", "WEB");
    }

    @Test
    @DisplayName("search: từ khoá được quote — dấu regex của người dùng không thành regex")
    void search_quote_tu_khoa() {
        NotifySendLogFilterRequest f = new NotifySendLogFilterRequest();
        f.setKeyword("a(b");

        service.search(searchRequest(f));

        // \Q...\E là cách Pattern.quote vô hiệu hoá mọi ký tự đặc biệt. Thiếu nó thì "a(b" làm
        // query nổ, và người dùng chèn được regex tuỳ ý (vd ".*" quét toàn bộ).
        assertThat(capturedQuery().getQueryObject().toJson()).contains("\\\\Q").contains("\\\\E");
    }

    // endregion

    // region 3. Phân trang ổn định

    @Test
    @DisplayName("inbox: LUÔN có tie-break _id (thiếu là trang 2 lặp/bỏ dòng của trang 1)")
    void inbox_luon_co_tie_break() {
        service.inbox(searchRequest(new NotifySendLogFilterRequest()), ME, APP);

        Sort sort = capturedQuery().getSortObject().isEmpty()
                ? Sort.unsorted() : Sort.by("dummy");
        // getSortObject() trả BSON nên kiểm bằng JSON cho rõ thứ tự.
        String sortJson = capturedQuery().getSortObject().toJson();
        assertThat(sortJson).contains("createdAt").contains("_id");
        assertThat(sort).isNotNull();
    }

    @Test
    @DisplayName("search: sort theo field KHÔNG index bị bỏ, không đẩy xuống Mongo")
    void search_bo_sort_theo_field_khong_index() {
        SortField bad = new SortField();
        bad.setField("renderedBody");
        bad.setDirection(SortDirection.ASC);

        SearchRequest<NotifySendLogFilterRequest> req = searchRequest(new NotifySendLogFilterRequest());
        req.setSorts(List.of(bad));
        service.search(req);

        // Sort trên field không index buộc Mongo gom cả kết quả vào bộ nhớ; quá 100MB là query bị
        // từ chối — lỗi chỉ xuất hiện khi collection đã lớn, tức là trên môi trường thật.
        String sortJson = capturedQuery().getSortObject().toJson();
        assertThat(sortJson).doesNotContain("renderedBody").contains("createdAt").contains("_id");
    }

    @Test
    @DisplayName("Chặn trên page size — size khổng lồ không kéo cả collection về heap")
    void chan_tren_page_size() {
        SearchRequest<NotifySendLogFilterRequest> req = searchRequest(new NotifySendLogFilterRequest());
        Pagination p = new Pagination();
        p.setPage(1);
        p.setSize(100_000);
        req.setPagination(p);

        var result = service.search(req);

        assertThat(result.getPageSize())
                .as("mỗi dòng chứa nội dung đã render (có thể vài KB) -> phải có chặn trên")
                .isLessThanOrEqualTo(200);
        assertThat(capturedQuery().getLimit()).isLessThanOrEqualTo(200);
    }

    // endregion

    // region 4. Hộp thư không rò dữ liệu vận hành

    @Test
    @DisplayName("inbox: KHÔNG trả errorMessage / providerResponse / variables ra người nhận")
    void inbox_khong_ro_du_lieu_van_hanh() {
        NotifySendLog doc = NotifySendLog.builder()
                .id("id-1")
                .eventCode("IMPORT_APPROVED")
                .channelCode("WEB")
                .recipient(ME)
                .renderedTitle("Tieu de")
                .renderedBody("Noi dung")
                .contentType("TEXT")
                .correlationId("corr-1")
                .createdAt(Instant.now())
                // 3 field dưới đây là dữ liệu VẬN HÀNH — không có lý do gì để người nhận thấy.
                .errorMessage("You have an unclosed #if")
                .providerResponse("{\"code\":0,\"apiKey\":\"SECRET\"}")
                .variables(java.util.Map.of("soDienThoaiNoiBo", "0900000000"))
                .templateId(9L)
                .requestId("req-1")
                .build();
        when(mongoTemplate.find(any(Query.class), eq(NotifySendLog.class))).thenReturn(List.of(doc));
        when(mongoTemplate.count(any(Query.class), eq(NotifySendLog.class))).thenReturn(1L);

        var page = service.inbox(searchRequest(new NotifySendLogFilterRequest()), ME, APP);

        assertThat(page.getContent()).singleElement().satisfies(item -> {
            InboxItemDto dto = item;
            assertThat(dto.getTitle()).isEqualTo("Tieu de");
            assertThat(dto.getBody()).isEqualTo("Noi dung");
            assertThat(dto.getContentType())
                    .as("FE cần biết body là HTML hay TEXT để hiển thị đúng")
                    .isEqualTo("TEXT");
            assertThat(dto.getCorrelationId()).isEqualTo("corr-1");
        });
        // Kiểm bằng chính danh sách getter của DTO: thêm field vận hành vào đó sau này là test đỏ.
        assertThat(InboxItemDto.class.getDeclaredFields())
                .extracting("name")
                .doesNotContain("errorMessage", "providerResponse", "variables", "templateId",
                        "requestId", "recipient", "orgUnitCode", "status");
    }

    // endregion

    // region 5. Đánh dấu đã đọc

    @Test
    @DisplayName("markRead: đọc kèm recipient — không đánh dấu được thông báo của người khác")
    void mark_read_kem_recipient() {
        when(repository.findByIdAndRecipient("id-1", ME)).thenReturn(java.util.Optional.empty());

        assertThat(service.markRead("id-1", ME)).isFalse();

        // Điều quan trọng: query PHẢI mang recipient. findById(id) trần là ai biết id thì đánh
        // dấu được thông báo của người khác.
        verify(repository).findByIdAndRecipient("id-1", ME);
    }

    @Test
    @DisplayName("markRead: đã đọc rồi thì KHÔNG ghi lại — giữ đúng mốc đọc đầu tiên")
    void mark_read_giu_moc_dau_tien() {
        Instant docLuc = Instant.parse("2026-09-01T10:00:00Z");
        NotifySendLog doc = NotifySendLog.builder().id("id-1").recipient(ME).readAt(docLuc).build();
        when(repository.findByIdAndRecipient("id-1", ME)).thenReturn(java.util.Optional.of(doc));

        assertThat(service.markRead("id-1", ME)).isTrue();

        verify(repository, never()).save(any());
        assertThat(doc.getReadAt()).isEqualTo(docLuc);
    }

    // endregion

    // region Fixture

    private SearchRequest<NotifySendLogFilterRequest> searchRequest(NotifySendLogFilterRequest filter) {
        SearchRequest<NotifySendLogFilterRequest> r = new SearchRequest<>();
        r.setFilter(filter);
        Pagination p = new Pagination();
        p.setPage(1);
        p.setSize(10);
        r.setPagination(p);
        return r;
    }

    private Query capturedQuery() {
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(captor.capture(), eq(NotifySendLog.class));
        return captor.getValue();
    }

    // endregion

    // region Hộp thư theo ứng dụng (14/10/2026)

    @Test
    @DisplayName("inbox + unread-count: chỉ phân hệ của app, chỉ lượt Đã gửi; link tương đối ghép địa chỉ gốc của app")
    void hop_thu_theo_ung_dung() {
        NotifySendLog rel = NotifySendLog.builder().id("a").moduleCode("DOC").link("/doc/1").createdAt(Instant.now()).build();
        NotifySendLog abs = NotifySendLog.builder().id("b").moduleCode("DOC").link("http://khac/x").createdAt(Instant.now()).build();
        when(mongoTemplate.find(any(Query.class), eq(NotifySendLog.class))).thenReturn(List.of(rel, abs));

        var page = service.inbox(searchRequest(new NotifySendLogFilterRequest()), ME, APP);

        String q = capturedQuery().getQueryObject().toJson();
        assertThat(q).contains("moduleCode").contains("DOC").contains("REPORT").contains("\"status\": \"SENT\"");
        assertThat(page.getContent()).extracting(InboxItemDto::getLink)
                .containsExactly("http://10.15.24.72:8095/doc/1", "http://khac/x");

        service.unreadCount(ME, APP);
        ArgumentCaptor<Query> count = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate, org.mockito.Mockito.atLeastOnce()).count(count.capture(), eq(NotifySendLog.class));
        assertThat(count.getValue().getQueryObject().toJson())
                .contains(ME).contains("moduleCode").contains("readAt");
    }

    // endregion
}
