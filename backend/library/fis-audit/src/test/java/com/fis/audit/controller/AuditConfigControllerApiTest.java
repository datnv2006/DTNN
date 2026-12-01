package com.fis.audit.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.audit.dto.AuditConfigDto;
import com.fis.audit.entity.AuditConfig;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.core.handler.GlobalExceptionHandler;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test gọi API thật của {@link AuditConfigController}: đi qua đủ tầng
 * HTTP → controller → service → repository → H2, không mock tầng nào.
 *
 * <p>Đây là mức kiểm chứng gần nhất với chạy thật mà làm được offline: unit test với mock không
 * chứng minh được controller có map đúng URL/verb, body có deserialize được, hay transaction có
 * commit không.</p>
 *
 * <p>KHÔNG kiểm được ở đây, phải thử trên DEV: {@code GET /tables} (native query trên
 * {@code ALL_TABLES}/{@code SYS_CONTEXT} — data dictionary riêng Oracle, H2 không có), đồng bộ
 * Redis, và đường Kafka → Mongo. Endpoint đó giờ chỉ còn một câu query không kèm logic nào,
 * nên phần không được phủ là nhỏ nhất có thể.</p>
 *
 * @since 12/08/2026
 */
@SpringBootTest
// addFilters=false: bỏ filter chain của Spring Security (fis-audit kéo theo fis-security nên
// security auto-config bật mặc định -> 401/403). Test này kiểm HỢP ĐỒNG API; phân quyền route
// audit do gateway siết, không do tầng service (CLAUDE.md §16b).
@AutoConfigureMockMvc(addFilters = false)
// Hai bean của fis-core nằm ngoài phạm vi scan của FisAuditTestApplication. Chạy thật thì
// ComponentScanConfig có quét com.fis.core, nên phải import vào test cho khớp hành vi:
// thiếu GlobalExceptionHandler thì NotFound/Validation trả 500 thay vì 404/400.
@Import({MessageHelper.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        // controller bị gate bởi cờ này — không bật thì bean không tồn tại, mọi request trả 404
        "audit.api.enabled=true",
        // audit.enabled để mặc định (false): không cần Redis/Kafka cho luồng cấu hình
        "spring.datasource.url=jdbc:h2:mem:audit-api;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        // KHÔNG loại auto-config Mongo: AuditLogQueryServiceImpl và AuditConsumerConfig trong cùng
        // library đều cần MongoTemplate. Driver Mongo chỉ mở kết nối khi có truy vấn thật, mà luồng
        // /audit-config không chạm Mongo — nên không cần Mongo chạy để test này xanh.
        "spring.data.mongodb.uri=mongodb://localhost:27017/audit-api-test"
})
class AuditConfigControllerApiTest {

    private static final String BASE = "/audit-config";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuditConfigRepository repository;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    @DisplayName("POST /save — tạo mới, trả về bản ghi có id")
    void insert() throws Exception {
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Plan").tableName("PLAN")
                                .enabled("Y").logInsert("Y").logUpdate("Y").logDelete("N")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.entityName").value("Plan"))
                .andExpect(jsonPath("$.data.logDelete").value("N"));

        assertThat(repository.findByEntityName("Plan")).isPresent();
    }

    @Test
    @DisplayName("POST /save lần hai cùng entityName — upsert, KHÔNG tạo dòng thứ hai")
    void insert_lan_hai_la_upsert() throws Exception {
        save("Plan", "PLAN", "Y");
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Plan").tableName("PLAN").enabled("N").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("N"));

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("PUT /update/{id} — sửa cờ của bản ghi đã có")
    void update() throws Exception {
        Long id = save("Plan", "PLAN", "Y").getId();

        mockMvc.perform(put(BASE + "/update/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Plan").tableName("PLAN")
                                .enabled("N").logInsert("N").logUpdate("Y").logDelete("N")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.enabled").value("N"));

        AuditConfig after = repository.findById(id).orElseThrow();
        assertThat(after.getLogInsert()).isEqualTo("N");
        assertThat(after.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("PUT /update/{id} với id không tồn tại — không tự tạo mới")
    void update_id_khong_ton_tai() throws Exception {
        mockMvc.perform(put(BASE + "/update/99999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder().entityName("Moi").build())))
                .andExpect(status().is4xxClientError());

        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("DELETE /delete/{id} — xoá thật khỏi DB")
    void delete_() throws Exception {
        Long id = save("Plan", "PLAN", "Y").getId();

        mockMvc.perform(delete(BASE + "/delete/" + id))
                .andExpect(status().isOk());

        assertThat(repository.findById(id)).isEmpty();
    }

    @Test
    @DisplayName("DELETE /delete/{id} với id không tồn tại — báo lỗi, không nuốt")
    void delete_id_khong_ton_tai() throws Exception {
        mockMvc.perform(delete(BASE + "/delete/99999"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("POST /search — phân trang, page 1-based như quy ước FE")
    void search() throws Exception {
        save("Plan", "PLAN", "Y");
        save("Goods", "GOODS", "N");
        save("Warehouse", "WAREHOUSE", "Y");

        mockMvc.perform(post(BASE + "/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{},"pagination":{"page":1,"size":10}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(3))
                // mặc định sắp theo entityName tăng dần
                .andExpect(jsonPath("$.data.content[0].entityName").value("Goods"));
    }

    @Test
    @DisplayName("POST /search — lọc theo từ khoá và công tắc tổng")
    void search_co_loc() throws Exception {
        save("Plan", "PLAN", "Y");
        save("Goods", "GOODS", "N");
        // Fixture thứ 3 phải chứa chữ "Plan" để phép lọc dưới đây khớp 2/3 bản ghi.
        // Trước 2026-08-13 chỗ này là PlanBatch; bảng đó đổi tên thành ImportExportBatch nên
        // không còn chứa "Plan" — dùng PlanDetail (cũng là bảng thật) để giữ nguyên ý định test.
        save("PlanDetail", "PLAN_DETAIL", "Y");

        mockMvc.perform(post(BASE + "/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{"keyword":"Plan","enabled":"Y"},"pagination":{"page":1,"size":10}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    @DisplayName("POST /search — trang 2 rỗng khi chỉ có 1 bản ghi (page 1-based -> offset đúng)")
    void search_trang_hai() throws Exception {
        save("Plan", "PLAN", "Y");

        mockMvc.perform(post(BASE + "/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{},"pagination":{"page":2,"size":10}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    @DisplayName("PUT /toggle/{id} — đảo công tắc Y <-> N")
    void toggle() throws Exception {
        Long id = save("Plan", "PLAN", "Y").getId();

        mockMvc.perform(put(BASE + "/toggle/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("N"));

        mockMvc.perform(put(BASE + "/toggle/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("Y"));
    }

    @Test
    @DisplayName("GET /active — chỉ trả bản ghi đang bật")
    void active() throws Exception {
        save("Plan", "PLAN", "Y");
        save("Goods", "GOODS", "N");

        mockMvc.perform(get(BASE + "/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].entityName").value("Plan"));
    }

    @Test
    @DisplayName("POST /save thiếu entityName — chặn ở tầng validate")
    void save_thieu_entityName() throws Exception {
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder().tableName("PLAN").build())))
                .andExpect(status().is4xxClientError());

        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("Vòng đời đầy đủ: insert -> search -> update -> search -> delete -> search")
    void vong_doi_day_du() throws Exception {
        // insert
        String body = mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("StockOrder").tableName("STOCK_ORDER").enabled("Y").build())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Number id = (Number) ((Map<?, ?>) objectMapper.readValue(body, Map.class).get("data")).get("id");

        // search thấy 1
        mockMvc.perform(post(BASE + "/search").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{},"pagination":{"page":1,"size":10}}"""))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // update
        mockMvc.perform(put(BASE + "/update/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("StockOrder").tableName("STOCK_ORDER").enabled("N").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("N"));

        // search vẫn 1, giá trị đã đổi
        mockMvc.perform(post(BASE + "/search").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{},"pagination":{"page":1,"size":10}}"""))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].enabled").value("N"));

        // delete
        mockMvc.perform(delete(BASE + "/delete/" + id)).andExpect(status().isOk());

        // search rỗng
        mockMvc.perform(post(BASE + "/search").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filter":{},"pagination":{"page":1,"size":10}}"""))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // region mặc định cờ

    @Test
    @DisplayName("POST /save không gửi cờ nào — cả 4 mặc định 'Y'")
    void save_khong_gui_co_thi_mac_dinh_Y() throws Exception {
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Document").tableName("DOCUMENT").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("Y"));

        AuditConfig saved = repository.findByEntityName("Document").orElseThrow();
        // enabled='Y' nghĩa là bảng này BẮT ĐẦU ghi vết ngay khi thêm — màn hình nên hỏi lại
        assertThat(saved.getEnabled()).isEqualTo("Y");
        assertThat(saved.getLogInsert()).isEqualTo("Y");
        assertThat(saved.getLogUpdate()).isEqualTo("Y");
        assertThat(saved.getLogDelete()).isEqualTo("Y");
    }

    @Test
    @DisplayName("POST /save gửi 'N' tường minh — tôn trọng, không ghi đè")
    void save_gui_N_thi_giu_nguyen() throws Exception {
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Document").tableName("DOCUMENT")
                                .enabled("N").logDelete("N").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("N"));

        assertThat(repository.findByEntityName("Document").orElseThrow().getLogDelete()).isEqualTo("N");
    }

    @Test
    @DisplayName("POST /save cờ viết thường 'n' — chuẩn hoá về 'N'")
    void save_co_viet_thuong_duoc_chuan_hoa() throws Exception {
        mockMvc.perform(post(BASE + "/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(AuditConfigDto.builder()
                                .entityName("Document").tableName("DOCUMENT").enabled(" n ").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value("N"));
    }

    @Test
    @DisplayName("Lưu thẳng qua repository không set cờ — @PrePersist cũng cho 'Y'")
    void prePersist_mac_dinh_Y() {
        AuditConfig saved = repository.saveAndFlush(
                AuditConfig.builder().entityName("Goods").tableName("GOODS").build());

        // ba nguồn (DDL DEFAULT 'Y' / @PrePersist / normalizeFlag) phải nói cùng một điều,
        // nếu không sẽ ra kết quả khác nhau tuỳ đường ghi
        assertThat(saved.getEnabled()).isEqualTo("Y");
        assertThat(saved.getLogInsert()).isEqualTo("Y");
    }

    // endregion

    // region Helpers

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }

    private AuditConfig save(String entityName, String tableName, String enabled) {
        return repository.saveAndFlush(AuditConfig.builder()
                .entityName(entityName).tableName(tableName).enabled(enabled)
                .logInsert("Y").logUpdate("Y").logDelete("Y")
                .build());
    }

    // endregion
}
