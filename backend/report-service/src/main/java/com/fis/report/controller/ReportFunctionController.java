package com.fis.report.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportFunctionDto;
import com.fis.report.dto.ReportMenuNodeDto;
import com.fis.report.service.ReportMenuService;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportGroup;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportGroupRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Danh mục CHỨC NĂNG của phân hệ báo cáo để hệ Quản trị người dùng tập trung PULL về khai & phân quyền.
 * Gồm: chức năng MENU (màn tĩnh) + chức năng REPORT (động theo mã báo cáo). Mã ổn định theo REPORT_CONFIG.code.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/report-functions")
@Tag(name = "ReportFunctionController", description = "Danh mục chức năng (cho phân quyền tập trung)")
public class ReportFunctionController {

    private final ReportConfigRepository reportConfigRepository;
    private final ReportGroupRepository reportGroupRepository;
    private final FunctionPermissionService permissionService;
    private final ReportMenuService reportMenuService;

    /** Danh sách chức năng tĩnh (mỗi màn quản trị 1 mã). */
    private static final List<ReportFunctionDto> STATIC_FUNCTIONS = List.of(
            fn("REPORT_CONNECTION", "Kết nối CSDL"),
            fn("REPORT_API_CONFIG", "Cấu hình nguồn API"),
            fn("REPORT_GROUP", "Nhóm báo cáo"),
            fn("REPORT_MANAGEMENT", "Quản lý báo cáo"),
            fn("REPORT_VIEWER", "Xem/Xuất báo cáo"),
            fn("REPORT_EXPORT_HISTORY", "Lịch sử báo cáo"));

    @GetMapping
    @Operation(summary = "Danh mục chức năng (MENU tĩnh + REPORT động theo mã) cho phân quyền tập trung")
    public ResponseEntity<Object> list() {
        List<ReportFunctionDto> result = new ArrayList<>(STATIC_FUNCTIONS);
        Map<Long, ReportGroup> groups = reportGroupRepository.findByStatusOrderByNameAsc(1).stream()
                .collect(Collectors.toMap(ReportGroup::getReportGroupId, g -> g));
        for (ReportConfig r : reportConfigRepository.findByStatusOrderByNameAsc(1)) {
            ReportGroup g = r.getReportGroupId() != null ? groups.get(r.getReportGroupId()) : null;
            result.add(ReportFunctionDto.builder()
                    .code(r.getCode()).name(r.getName()).type("REPORT")
                    .groupCode(g != null ? g.getCode() : null)
                    .groupName(g != null ? g.getName() : null)
                    .build());
        }
        return ResponseBuilder.ok(result);
    }

    @GetMapping("/menu")
    @Operation(summary = "Cây menu báo cáo (nhóm lồng nhau, lá là báo cáo) đầy đủ (đăng nhập là đủ quyền)")
    public ResponseEntity<Object> menu() {
        List<ReportMenuNodeDto> tree = reportMenuService.build();
        return ResponseBuilder.ok(tree);
    }

    @GetMapping("/menu/all")
    @Operation(summary = "Cây menu báo cáo ĐẦY ĐỦ — category-service gộp sidebar")
    public ResponseEntity<Object> menuAll() {
        return ResponseBuilder.ok(reportMenuService.buildAll());
    }

    @GetMapping("/my")
    @Operation(summary = "Mã chức năng người dùng hiện tại được cấp (all=true nếu không giới hạn)")
    public ResponseEntity<Object> my() {
        return permissionService.grantedCodes()
                .<ResponseEntity<Object>>map(codes -> ResponseBuilder.ok(Map.of("all", false, "codes", codes)))
                .orElseGet(() -> ResponseBuilder.ok(Map.of("all", true, "codes", List.of())));
    }

    private static ReportFunctionDto fn(String code, String name) {
        return ReportFunctionDto.builder().code(code).name(name).type("MENU").build();
    }
}
