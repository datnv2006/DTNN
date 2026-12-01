package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.inventory.dto.DocRegisterImportResultDto;
import com.fis.inventory.model.request.DocRegisterFilterRequest;
import com.fis.inventory.service.DocRegisterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Nối dây HTTP của màn Quản lý chứng thư: đường dẫn, tên file tải về, nhận file nhập, truyền body tìm kiếm. */
class DocRegisterControllerTest {

    private DocRegisterService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(DocRegisterService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DocRegisterController(service)).build();
    }

    @Test
    @DisplayName("Xuất danh sách: tên file = tên danh sách không dấu, nối bằng '-' (md dòng 63)")
    void export_namesFileLikeTheList() throws Exception {
        byte[] bytes = {1, 2, 3};
        when(service.exportList(any())).thenReturn(bytes);

        mvc.perform(post("/doc-register/export").contentType(MediaType.APPLICATION_JSON).content("{\"filter\":{}}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Quan-ly-chung-thu.xlsx\""))
                .andExpect(content().bytes(bytes));
    }

    @Test
    @DisplayName("File mẫu nhập tải về với tên riêng")
    void importTemplate_download() throws Exception {
        when(service.importTemplate()).thenReturn(new byte[] {9});

        mvc.perform(get("/doc-register/import-template"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"tra-cuu-chung-tu_mau.xlsx\""));
    }

    @Test
    @DisplayName("Nhập từ file: nhận multipart 'file' + các tệp 'attachments' (anh Tú A2) và trả kết quả từng dòng")
    @SuppressWarnings("unchecked")
    void import_acceptsMultipartFileAndAttachments() throws Exception {
        when(service.importFile(any(), any())).thenReturn(DocRegisterImportResultDto.builder()
                .imported(1).skipped(1).errors(List.of("Dòng 3: lỗi")).build());
        MockMultipartFile file = new MockMultipartFile("file", "nhap.csv", "text/csv", "a;b".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile first = new MockMultipartFile("attachments", "a.pdf", "application/pdf", new byte[] {1});
        MockMultipartFile second = new MockMultipartFile("attachments", "b.pdf", "application/pdf", new byte[] {2});

        mvc.perform(multipart("/doc-register/import").file(file).file(first).file(second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(1))
                .andExpect(jsonPath("$.data.skipped").value(1))
                .andExpect(jsonPath("$.data.errors[0]").value("Dòng 3: lỗi"));

        ArgumentCaptor<MultipartFile> sent = ArgumentCaptor.forClass(MultipartFile.class);
        ArgumentCaptor<List<MultipartFile>> attachments = ArgumentCaptor.forClass(List.class);
        verify(service).importFile(sent.capture(), attachments.capture());
        assertThat(sent.getValue().getOriginalFilename()).isEqualTo("nhap.csv");
        assertThat(attachments.getValue()).extracting(MultipartFile::getOriginalFilename).containsExactly("a.pdf", "b.pdf");
    }

    @Test
    @DisplayName("Tìm kiếm: body SearchRequest (filter + pagination 1-based) tới được service nguyên vẹn")
    void search_passesRequestBody() throws Exception {
        mvc.perform(post("/doc-register/search").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filter\":{\"keyword\":\"chung thu\",\"docDateFrom\":\"2026-06-01\",\"treeGoodsId\":7},"
                                + "\"pagination\":{\"page\":2,\"size\":15}}"))
                .andExpect(status().isOk());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<SearchRequest<DocRegisterFilterRequest>> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(service).search(captor.capture());
        assertThat(captor.getValue().getFilter().getKeyword()).isEqualTo("chung thu");
        assertThat(captor.getValue().getFilter().getDocDateFrom()).hasToString("2026-06-01");
        assertThat(captor.getValue().getFilter().getTreeGoodsId()).isEqualTo(7L);
        assertThat(captor.getValue().getPagination().getPage()).isEqualTo(2);
        assertThat(captor.getValue().getPagination().getSize()).isEqualTo(15);
    }

    @Test
    @DisplayName("Xóa gọi xóa MỀM của service; cây và nguồn combobox có endpoint GET riêng")
    void deleteTreeAndOptions() throws Exception {
        mvc.perform(delete("/doc-register/delete/5")).andExpect(status().isOk());
        verify(service).delete(5L);

        mvc.perform(get("/doc-register/tree")).andExpect(status().isOk());
        verify(service).getTree();
        mvc.perform(get("/doc-register/options")).andExpect(status().isOk());
        verify(service).getOptions();
        mvc.perform(get("/doc-register/12")).andExpect(status().isOk());
        verify(service).getById(12L);
    }
}
