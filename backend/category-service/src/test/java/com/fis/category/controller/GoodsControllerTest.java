package com.fis.category.controller;

import com.fis.category.dto.GoodsImportResultDto;
import com.fis.category.dto.GoodsChildDto;
import com.fis.category.service.GoodsAttachmentService;
import com.fis.category.service.GoodsService;
import com.fis.common.model.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoodsControllerTest {

    @Mock
    private GoodsService goodsService;

    @Mock
    private GoodsAttachmentService goodsAttachmentService;

    private GoodsController controller;

    @BeforeEach
    void setUp() {
        controller = new GoodsController(goodsService, goodsAttachmentService);
    }

    @Test
    void importExcel_WhenRowsHaveErrors_ReturnsBadRequestWithImportResult() {
        GoodsImportResultDto result = GoodsImportResultDto.builder()
                .totalRows(2)
                .successRows(1)
                .errorRows(1)
                .errorMessages(List.of("Dòng 2: Mã hàng cha không tồn tại"))
                .build();
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[0]);
        when(goodsService.importExcel(file)).thenReturn(result);

        ResponseEntity<Object> response = controller.importExcel(file);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ApiResponse<?> apiResponse = assertInstanceOf(ApiResponse.class, response.getBody());
        assertInstanceOf(GoodsImportResultDto.class, apiResponse.getData());
        assertEquals(1, ((GoodsImportResultDto) apiResponse.getData()).getErrorRows());
    }

    @Test
    void importExcel_WhenAllRowsSucceed_ReturnsOk() {
        GoodsImportResultDto result = GoodsImportResultDto.builder()
                .totalRows(1)
                .successRows(1)
                .errorRows(0)
                .build();
        MockMultipartFile file = new MockMultipartFile(
                "file", "goods.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[0]);
        when(goodsService.importExcel(file)).thenReturn(result);

        ResponseEntity<Object> response = controller.importExcel(file);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        ApiResponse<?> apiResponse = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals(1, ((GoodsImportResultDto) apiResponse.getData()).getSuccessRows());
    }

    @Test
    void getGoodsChildren_ReturnsDirectChildList() {
        List<GoodsChildDto> children = List.of(
                GoodsChildDto.builder().id(2L).code("CHILD").name("Hàng con").status(0).build());
        when(goodsService.getGoodsChildren(1L)).thenReturn(children);

        ResponseEntity<Object> response = controller.getGoodsChildren(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        ApiResponse<?> apiResponse = assertInstanceOf(ApiResponse.class, response.getBody());
        assertEquals(children, apiResponse.getData());
    }
}
