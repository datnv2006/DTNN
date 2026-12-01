package com.fis.category.controller;

import com.business.common.constants.DocContextKeys;
import com.fis.category.service.DocTypeService;
import com.fis.common.model.response.ApiResponse;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Ô chọn tham số ở màn Cấu hình chứng từ lấy khoá ngữ cảnh từ đúng nguồn chung {@link DocContextKeys}. */
class DocTypeControllerContextKeysTest {

    @Test
    void contextKeys_returnsTheSharedContextKeysSortedAlphabetically() {
        var controller = new DocTypeController(mock(DocTypeService.class), mock(MessageHelper.class));

        ResponseEntity<Object> response = controller.contextKeys();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isInstanceOf(ApiResponse.class);
        List<String> keys = ((List<?>) ((ApiResponse<?>) response.getBody()).getData()).stream().map(String::valueOf).toList();
        assertThat(keys).containsExactlyInAnyOrderElementsOf(DocContextKeys.ALL)
                .isSorted()
                .contains(DocContextKeys.DIRECTION);
    }
}
