package com.fis.configengine.controller;

import com.fis.configengine.service.MyWorkService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Màn "Việc của tôi" (trang chủ fe-angular {@code /}). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/my-work")
@Tag(name = "MyWorkController", description = "Việc của tôi — chờ duyệt / đã thực hiện (chứng từ + báo cáo)")
public class MyWorkController {

    private final MyWorkService myWorkService;

    @GetMapping("/summary")
    @Operation(summary = "Việc của người đang đăng nhập",
            description = "Chờ duyệt = task đang giao cho mình; Đã thực hiện = dòng ký/từ chối của mình trong doneDays "
                    + "ngày qua (mặc định 7, kẹp trong 1..90).")
    public ResponseEntity<Object> summary(@RequestParam(value = "doneDays", required = false) Integer doneDays) {
        return ResponseBuilder.ok(myWorkService.summary(doneDays));
    }
}
