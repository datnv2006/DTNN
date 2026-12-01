package com.fis.configengine.controller;

import com.fis.configengine.service.impl.DocBranchKeyService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Mã nhánh lưu riêng (DOC_HEADER.BRANCH_KEY) — gán cho dữ liệu nhập cũ một lần sau khi triển khai. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/business-minutes/branch-keys")
@Tag(name = "DocBranchKeyController", description = "Mã nhánh chứng từ nhập hàng")
public class DocBranchKeyController {

    private static final int MAX_LIMIT = 500;

    private final DocBranchKeyService branchKeys;

    @PostMapping("/backfill")
    @Operation(summary = "Gán mã nhánh cho chứng từ nhập cũ",
            description = "Quét chứng từ nhập còn hiệu lực chưa có BRANCH_KEY, id > afterId, tối đa limit bản (≤ 500); "
                    + "gán theo cách suy của cây tiến trình. Gọi lặp với afterId = lastId tới khi scanned = 0. "
                    + "Chứng từ không suy được nhánh giữ trống (cây vẫn suy lúc đọc).")
    public ResponseEntity<Object> backfill(@RequestParam(value = "afterId", required = false) Long afterId,
                                           @RequestParam(value = "limit", defaultValue = "200") int limit) {
        return ResponseBuilder.ok(branchKeys.backfill(afterId, Math.clamp(limit, 1, MAX_LIMIT)));
    }
}
