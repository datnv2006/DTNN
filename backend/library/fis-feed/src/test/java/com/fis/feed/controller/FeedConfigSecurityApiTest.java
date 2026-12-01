package com.fis.feed.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.handler.GlobalExceptionHandler;
import com.fis.core.helper.MessageHelper;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedFieldDto;
import com.fis.feed.repository.FeedConfigRepository;
import com.fis.feed.repository.FeedFieldRepository;
import com.fis.feed.schema.ColumnCatalog;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedConfigApiService;
import com.fis.feed.service.FeedConfigCache;
import com.fis.feed.service.FeedConfigValidator;
import com.fis.feed.service.FeedService;
import com.fis.feed.service.FeedSourceMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Khai thác từ báo cáo rà bảo mật (02/11), chạy qua HTTP với validator + guard THẬT (chỉ catalog/DB giả):
 * S1 đọc bảng nhạy cảm, S2 ghi vào topic/connection nội bộ, L2 dò cột, L3 size, meta cho FE.
 */
class FeedConfigSecurityApiTest {

    private final FeedConfigRepository configRepository = mock(FeedConfigRepository.class);
    private final FeedFieldRepository fieldRepository = mock(FeedFieldRepository.class);
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private final MessageHelper messageHelper = mock(MessageHelper.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ColumnCatalog catalog = new ColumnCatalog() {
            @Override
            public Map<String, String> columns(String table) {
                Map<String, String> m = new LinkedHashMap<>();
                switch (table) {
                    case "ITG_ENDPOINT" -> {
                        m.put("ITG_ENDPOINT_ID", "NUMBER");
                        m.put("CODE", "VARCHAR2");
                        m.put("CREDENTIAL_ENC", "CLOB");
                        m.put("AUTH_USERNAME", "VARCHAR2");
                    }
                    case "NTF_CLIENT_APP" -> m.put("FCM_CREDENTIAL_ENC", "CLOB");
                    case "GOODS" -> {
                        m.put("GOODS_ID", "NUMBER");
                        m.put("NAME", "VARCHAR2");
                        m.put("API_TOKEN", "VARCHAR2");
                        m.put("PASSWORD_HASH", "VARCHAR2");
                        m.put("SECRET_NOTE", "VARCHAR2");
                        m.put("STATUS", "NUMBER");
                    }
                    case "DOC_HEADER" -> {
                        m.put("DOC_HEADER_ID", "NUMBER");
                        m.put("DOC_NO", "VARCHAR2");
                        m.put("EXT_SIGN_SECRET", "VARCHAR2");
                    }
                    default -> {
                        // bảng khác: danh mục cột rỗng
                    }
                }
                return m;
            }

            @Override
            public Optional<String> primaryKey(String table) {
                return Optional.of(table + "_ID");
            }

            @Override
            public void refresh() {
                // danh mục cột dựng sẵn trong test, không có cache để làm mới
            }
        };
        FeedProperties properties = new FeedProperties();
        FeedSchemaGuard guard = new FeedSchemaGuard(catalog, properties);
        FeedConfigValidator validator = new FeedConfigValidator(configRepository, guard, metadata, properties);
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> "msg:" + i.getArgument(0));
        when(messageHelper.getMessage(anyString())).thenAnswer(i -> "msg:" + i.getArgument(0));
        when(metadata.docTypeExists("PNK")).thenReturn(true);
        when(configRepository.findBySourceKindAndSourceRefAndTargetTable(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(configRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        FeedConfigApiService service = new FeedConfigApiService(configRepository, fieldRepository, validator,
                mock(FeedConfigCache.class), mock(FeedService.class), metadata, guard, messageHelper, properties);
        mvc = MockMvcBuilders.standaloneSetup(new FeedConfigController(service, messageHelper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private FeedConfigDto table(String ref, String column) {
        FeedConfigDto d = new FeedConfigDto();
        d.setSourceKind("TABLE");
        d.setSourceRef(ref);
        d.setTargetTable("x1");
        d.setSourceCode("X");
        d.setStatus(0);
        d.setFields(List.of(new FeedFieldDto(null, column, "secret", "MAIN", 1)));
        return d;
    }

    private String json(FeedConfigDto d) throws Exception {
        return mapper.writeValueAsString(d);
    }

    // ---------------------------------------------------------------- S1

    @Test
    void s1KhaiThacTableTroToItgEndpointDocCredentialEncBiChan400() throws Exception {
        // đúng kịch bản của báo cáo: TABLE ITG_ENDPOINT + CREDENTIAL_ENC, status=0 để chỉ preview
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON)
                        .content(json(table("ITG_ENDPOINT", "CREDENTIAL_ENC"))))
                .andExpect(status().isBadRequest());
        verify(configRepository, never()).save(any());
    }

    @Test
    void s1BangNhayCamKhacCungBiChan() throws Exception {
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON)
                .content(json(table("NTF_CLIENT_APP", "FCM_CREDENTIAL_ENC")))).andExpect(status().isBadRequest());
        verify(configRepository, never()).save(any());
    }

    @Test
    void s1CotNhayCamTrenBangDuocPhepBiChan() throws Exception {
        for (String col : List.of("API_TOKEN", "PASSWORD_HASH", "SECRET_NOTE")) {
            mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON)
                    .content(json(table("GOODS", col)))).andExpect(status().isBadRequest());
        }
        verify(configRepository, never()).save(any());
    }

    @Test
    void s1BangDuocPhepVaCotThuongLuuDuoc() throws Exception {
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(table("GOODS", "NAME"))))
                .andExpect(status().isOk());
        verify(configRepository).save(any());
    }

    @Test
    void s1CotNhayCamCuaDocHeaderBiChanCoKhiLamBoLoc() throws Exception {
        FeedConfigDto d = table("PNK", "DOC_NO");
        d.setSourceKind("DOC");
        d.setFilterColumn("EXT_SIGN_SECRET");
        d.setFilterValues("x");
        d.setFields(List.of());
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isBadRequest());
        verify(configRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- L2

    @Test
    void l2SourceFieldsTableNgoaiAllowlistBi400() throws Exception {
        mvc.perform(get("/feed-config/source-fields").param("kind", "TABLE").param("ref", "ITG_ENDPOINT"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void l2SourceFieldsTableChiTraCotKhongNhayCam() throws Exception {
        mvc.perform(get("/feed-config/source-fields").param("kind", "TABLE").param("ref", "goods"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.header[?(@.ref=='NAME')]").exists())
                .andExpect(jsonPath("$.data.header[?(@.ref=='API_TOKEN')]").doesNotExist())
                .andExpect(jsonPath("$.data.header[?(@.ref=='PASSWORD_HASH')]").doesNotExist())
                .andExpect(jsonPath("$.data.header[?(@.ref=='SECRET_NOTE')]").doesNotExist());
    }

    // ---------------------------------------------------------------- S2

    private FeedConfigDto doc(String topic, String connection) {
        FeedConfigDto d = new FeedConfigDto();
        d.setSourceKind("DOC");
        d.setSourceRef("PNK");
        d.setTargetTable("pl28_pnk");
        d.setSourceCode("QLHDT");
        d.setTopic(topic);
        d.setConnectionName(connection);
        d.setFields(List.of());
        return d;
    }

    @Test
    void s2TopicNoiBoBi400() throws Exception {
        for (String topic : List.of("dtnn.doc.cancelled", "dtnn.audit.entity-change", "dtnn.notify.outbound-event",
                "dtnn.dwh", "dtnn.dwh.", "DTNN.DWH.x", "other.dtnn.dwh.x")) {
            mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(doc(topic, null))))
                    .andExpect(status().isBadRequest());
        }
        verify(configRepository, never()).save(any());
    }

    @Test
    void s2ConnectionNoiBoBi400() throws Exception {
        for (String conn : List.of("audit", "notify", "httplog", "docevent", "main")) {
            mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON)
                    .content(json(doc("dtnn.dwh.pl28_pnk", conn)))).andExpect(status().isBadRequest());
        }
        verify(configRepository, never()).save(any());
    }

    @Test
    void s2TopicVaConnectionDungLuuDuocVaMacDinhLaDwh() throws Exception {
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(doc(null, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.topic").value("dtnn.dwh.pl28_pnk"))
                .andExpect(jsonPath("$.data.connectionName").value("dwh"));
    }

    // ---------------------------------------------------------------- §9 kiểu tên khoá

    @Test
    void keyStyleCamelLuuDuocVaTraRaTrongDto() throws Exception {
        FeedConfigDto d = doc(null, null);
        d.setKeyStyle("CAMEL");
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.keyStyle").value("CAMEL"));
        org.mockito.ArgumentCaptor<com.fis.feed.entity.FeedConfig> saved =
                org.mockito.ArgumentCaptor.forClass(com.fis.feed.entity.FeedConfig.class);
        verify(configRepository).save(saved.capture());
        org.assertj.core.api.Assertions.assertThat(saved.getValue().getKeyStyle()).isEqualTo("CAMEL");
    }

    @Test
    void keyStyleBoTrongLaSnake() throws Exception {
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(doc(null, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.keyStyle").value("EN_CAMEL"));
    }

    @Test
    void keyStyleNgoaiSnakeCamelBi400VaKhongLuu() throws Exception {
        FeedConfigDto d = doc(null, null);
        d.setKeyStyle("KEBAB");
        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isBadRequest());
        verify(configRepository, never()).save(any());
    }

    @Test
    void entityMacDinhJavaLaSnakeVuHibernateChenNullTuongMinh() {
        org.assertj.core.api.Assertions.assertThat(new com.fis.feed.entity.FeedConfig().getKeyStyle()).isEqualTo("EN_CAMEL");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.entity.FeedConfig.builder().build().getKeyStyle())
                .isEqualTo("EN_CAMEL");
    }

    // ---------------------------------------------------------------- L3

    @Test
    void l3SizeNgoaiKhoang1Den200Bi400() throws Exception {
        for (int size : new int[]{0, -1, 201, 100000}) {
            mvc.perform(post("/feed-config/search").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pagination\":{\"page\":1,\"size\":" + size + "}}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void l3SizeBienHopLeDuocChapNhan() throws Exception {
        when(configRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));
        for (int size : new int[]{1, 200}) {
            mvc.perform(post("/feed-config/search").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"pagination\":{\"page\":1,\"size\":" + size + "}}")).andExpect(status().isOk());
        }
    }

    // ---------------------------------------------------------------- meta

    @Test
    void metaTraDungBonKhoaChoFe() throws Exception {
        mvc.perform(get("/feed-config/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowedTables.length()").value(16))
                .andExpect(jsonPath("$.data.allowedTables[0]").value("DOCUMENT_FILE"))
                .andExpect(jsonPath("$.data.allowedTables[15]").value("WAREHOUSE"))
                .andExpect(jsonPath("$.data.allowedConnections[0]").value("dwh"))
                .andExpect(jsonPath("$.data.topicPrefix").value("dtnn.dwh."))
                .andExpect(jsonPath("$.data.reservedNames.length()").value(9))
                .andExpect(jsonPath("$.data.reservedNames[?(@=='so_dong')]").exists())
                .andExpect(jsonPath("$.data.reservedNames[?(@=='du_lieu')]").exists())
                .andExpect(jsonPath("$.data.keyStyles.length()").value(3))
                .andExpect(jsonPath("$.data.keyStyles[0]").value("SNAKE"))
                .andExpect(jsonPath("$.data.keyStyles[1]").value("CAMEL"))
                .andExpect(jsonPath("$.data.keyStyles[2]").value("EN_CAMEL"))
                // reservedNames cũ = bộ SNAKE (FE cũ không vỡ); reservedNamesByStyle theo từng kiểu
                .andExpect(jsonPath("$.data.reservedNamesByStyle.SNAKE.length()").value(9))
                .andExpect(jsonPath("$.data.reservedNamesByStyle.SNAKE[?(@=='phien_ban')]").exists())
                .andExpect(jsonPath("$.data.reservedNamesByStyle.CAMEL[?(@=='phienBan')]").exists())
                .andExpect(jsonPath("$.data.reservedNamesByStyle.EN_CAMEL.length()").value(9))
                .andExpect(jsonPath("$.data.reservedNamesByStyle.EN_CAMEL[?(@=='sourceKey')]").exists())
                .andExpect(jsonPath("$.data.reservedNamesByStyle.EN_CAMEL[?(@=='data')]").exists());
    }

    // ---------------------------------------------------------------- hằng

    @Test
    void hangSoBatDauBangDauBangLuuDuocKhongCanTonTai() throws Exception {
        FeedConfigDto d = doc(null, null);
        d.setFields(List.of(new FeedFieldDto(null, "=QLHDT-xx", "nguon_goc", "DATA", 1),
                new FeedFieldDto(null, "=" + "a".repeat(99), "dai_99", "MAIN", 2)));

        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isOk());
    }

    @Test
    void hangSoQua99KyTuBi400() throws Exception {
        FeedConfigDto d = doc(null, null);
        d.setFields(List.of(new FeedFieldDto(null, "=" + "a".repeat(100), "dai", "MAIN", 1)));

        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void hangSoKhongApDungChoGrid() throws Exception {
        FeedConfigDto d = doc(null, null);
        d.setFields(List.of(new FeedFieldDto("chiTiet", "=x", "mang", "GRID", 1)));

        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(json(d)))
                .andExpect(status().isBadRequest());
    }
}
