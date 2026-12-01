package com.fis.feed.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.handler.GlobalExceptionHandler;
import com.fis.core.helper.MessageHelper;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedFieldDto;
import com.fis.feed.entity.FeedConfig;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.repository.FeedConfigRepository;
import com.fis.feed.repository.FeedFieldRepository;
import com.fis.feed.service.FeedConfigApiService;
import com.fis.feed.service.FeedConfigCache;
import com.fis.feed.service.FeedConfigValidator;
import com.fis.feed.service.FeedService;
import com.fis.feed.service.FeedSourceMetadata;
import com.fis.feed.schema.FeedSchemaGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hợp đồng HTTP của /feed-config: đường dẫn, JSON camelCase, lỗi cấu hình ⇒ 400, không có id ⇒ 404. */
class FeedConfigControllerTest {

    private final FeedConfigRepository configRepository = mock(FeedConfigRepository.class);
    private final FeedFieldRepository fieldRepository = mock(FeedFieldRepository.class);
    private final FeedConfigValidator validator = mock(FeedConfigValidator.class);
    private final FeedConfigCache cache = mock(FeedConfigCache.class);
    private final FeedService feedService = mock(FeedService.class);
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private final FeedSchemaGuard guard = mock(FeedSchemaGuard.class);
    private final MessageHelper messageHelper = mock(MessageHelper.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> "msg:" + i.getArgument(0));
        when(messageHelper.getMessage(anyString())).thenAnswer(i -> "msg:" + i.getArgument(0));
        FeedConfigApiService service = new FeedConfigApiService(configRepository, fieldRepository, validator, cache,
                feedService, metadata, guard, messageHelper, new com.fis.feed.config.FeedProperties());
        mvc = MockMvcBuilders.standaloneSetup(new FeedConfigController(service, messageHelper))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private FeedConfigDto body() {
        FeedConfigDto d = new FeedConfigDto();
        d.setSourceKind("DOC");
        d.setSourceRef("PNK");
        d.setTargetTable("pl28_phieu_nhap_kho");
        d.setSourceCode("QLHDT");
        d.setTopic("dtnn.dwh.pl28_phieu_nhap_kho");
        d.setFields(List.of(new FeedFieldDto(null, "docNo", "so_phieu", "MAIN", 1)));
        return d;
    }

    @Test
    void taoThanhCongTraCauHinhCamelCaseKemFields() throws Exception {
        when(configRepository.save(any(FeedConfig.class))).thenAnswer(i -> {
            FeedConfig c = i.getArgument(0);
            c.setId(11L);
            return c;
        });
        when(fieldRepository.saveAll(any())).thenAnswer(i -> i.getArgument(0));

        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(11))
                .andExpect(jsonPath("$.data.targetTable").value("pl28_phieu_nhap_kho"))
                .andExpect(jsonPath("$.data.fields[0].targetSlot").value("MAIN"))
                .andExpect(jsonPath("$.data.fields[0].gridKey").doesNotExist());
        verify(cache).refresh();
    }

    @Test
    void cauHinhSaiTraVeBadRequestVaKhongLuu() throws Exception {
        doThrow(new FeedConfigException("feedConfig.validation.topic.invalid", "x y")).when(validator).validate(any(), any());

        mvc.perform(post("/feed-config").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body())))
                .andExpect(status().isBadRequest());
        verify(configRepository, never()).save(any());
    }

    @Test
    void suyThayCaBoFields() throws Exception {
        FeedConfig existing = FeedConfig.builder().id(3L).sourceKind("DOC").sourceRef("PNK").targetTable("t")
                .status(1).build();
        when(configRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(configRepository.save(any(FeedConfig.class))).thenAnswer(i -> i.getArgument(0));
        when(fieldRepository.saveAll(any())).thenAnswer(i -> i.getArgument(0));

        mvc.perform(put("/feed-config/3").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body())))
                .andExpect(status().isOk());
        verify(fieldRepository).deleteByFeedConfigId(3L);
    }

    @Test
    void khongCoIdTra404() throws Exception {
        when(configRepository.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/feed-config/99")).andExpect(status().isNotFound());
        mvc.perform(delete("/feed-config/99")).andExpect(status().isNotFound());
    }

    @Test
    void sourceFieldsTraHeaderVaGrids() throws Exception {
        when(metadata.docTypeExists("PNK")).thenReturn(true);
        when(metadata.docFields("PNK", null)).thenReturn(List.of(new FeedSourceMetadata.Item("docNo", "Số phiếu")));
        when(metadata.docGrids("PNK")).thenReturn(List.of(new FeedSourceMetadata.Item("chiTiet", "Chi tiết")));
        when(metadata.docFields("PNK", "chiTiet")).thenReturn(List.of(new FeedSourceMetadata.Item("matHang", "Mặt hàng")));
        when(guard.hasColumn(anyString(), anyString())).thenReturn(false);

        mvc.perform(get("/feed-config/source-fields").param("kind", "DOC").param("ref", "PNK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.header[0].ref").value("docNo"))
                .andExpect(jsonPath("$.data.grids[0].gridKey").value("chiTiet"))
                .andExpect(jsonPath("$.data.grids[0].fields[0].label").value("Mặt hàng"));
    }

    @Test
    void sourceFieldsKindLaBiTuChoi() throws Exception {
        mvc.perform(get("/feed-config/source-fields").param("kind", "SQL").param("ref", "SELECT 1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void previewTraObjectJsonVaKhongGui() throws Exception {
        when(configRepository.findById(3L)).thenReturn(Optional.of(FeedConfig.builder().id(3L).build()));
        com.fis.feed.model.FeedDefinition def = new com.fis.feed.model.FeedDefinition(3L, "DOC", "PNK", null, List.of(),
                "t", "QLHDT", "1.0", "main", "t", true, List.of());
        when(cache.load(3L)).thenReturn(Optional.of(def));
        java.util.Map<String, Object> msg = new java.util.LinkedHashMap<>();
        msg.put("bang", "t");
        msg.put("khoa_nguon", "123");
        msg.put("ghi_chu", null);
        when(feedService.preview(def, "123")).thenReturn(com.fis.feed.service.FeedRecordBuilder.toTree(msg));

        mvc.perform(post("/feed-config/3/preview").param("key", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bang").value("t"))
                .andExpect(jsonPath("$.data.khoa_nguon").value("123"))
                // trường null vẫn có mặt (cây JSON không chịu NON_NULL của mapper ứng dụng)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("\"ghi_chu\":null")));
    }

    @Test
    void previewKhongThayBanGhiTra400() throws Exception {
        when(configRepository.findById(3L)).thenReturn(Optional.of(FeedConfig.builder().id(3L).build()));
        com.fis.feed.model.FeedDefinition def = new com.fis.feed.model.FeedDefinition(3L, "DOC", "PNK", null, List.of(),
                "t", "QLHDT", "1.0", "main", "t", true, List.of());
        when(cache.load(3L)).thenReturn(Optional.of(def));
        when(feedService.preview(any(), anyString())).thenThrow(new FeedConfigException("feedConfig.preview.recordNotFound"));

        mvc.perform(post("/feed-config/3/preview").param("key", "1")).andExpect(status().isBadRequest());
    }

    @Test
    void refreshCache() throws Exception {
        mvc.perform(post("/feed-config/refresh-cache")).andExpect(status().isOk());
        verify(cache).refresh();
    }

    @Test
    void searchNhanBodyKhuonAuditConfig() throws Exception {
        when(configRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(
                        FeedConfig.builder().id(1L).targetTable("a").sourceKind("DOC").sourceRef("PNK").status(1).build())));
        String json = "{\"filter\":{\"sourceKind\":\"DOC\",\"status\":1},\"pagination\":{\"page\":1,\"size\":10},"
                + "\"sorts\":[{\"field\":\"targetTable\",\"direction\":\"ASC\"}]}";

        mvc.perform(post("/feed-config/search").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].targetTable").value("a"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }
}
