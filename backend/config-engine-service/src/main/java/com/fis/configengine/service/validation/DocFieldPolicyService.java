package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.service.DocFieldOptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Áp {@code VISIBLE_WHEN}, {@code READONLY_WHEN} và {@code DEFAULT_EXPR} của {@code DOC_TYPE_FIELD} lên {@code attrs}
 * client gửi, trước khi kiểm tra luật và ghi DB — để cấu hình không chỉ có hiệu lực trên giao diện.
 *
 * <ul>
 *   <li><b>VISIBLE_WHEN</b>: trường đang ẩn theo điều kiện là không áp dụng ⇒ bỏ khỏi {@code attrs}, không ghi.</li>
 *   <li><b>READONLY_WHEN</b>: áp biểu thức ĐIỀU KIỆN. {@code ALWAYS} thường bỏ qua ở backend — cờ này cũng gắn cho ô
 *       hệ thống tự điền (tra cứu), phân biệt "người dùng sửa" với "hệ thống điền" là việc của FE. Trường đang khoá
 *       thì bỏ khoá khỏi {@code attrs}: sửa ⇒ giữ nguyên giá trị đã lưu ({@code upsertAttrs} không đụng key vắng
 *       mặt); tạo mới ⇒ để trống rồi mới tới DEFAULT_EXPR. Riêng {@code ALWAYS + SOURCE_VALUE()} cũng tuân theo
 *       chính sách này: tạo mới tính lại từ nguồn, sửa giữ snapshot đã lưu.</li>
 *   <li><b>DEFAULT_EXPR</b>: chỉ khi TẠO MỚI và client để trống ô đó — không bao giờ ghi đè giá trị client đã gửi
 *       (FE cho người dùng ghi đè mặc định bằng tay, backend không biết ô nào được ghi đè).
 *       {@code SOURCE_VALUE()} lấy kết quả duy nhất từ nguồn SQL/API đã cấu hình của trường.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocFieldPolicyService {

    /** {@code VISIBLE_WHEN} của ô hệ thống luôn ẩn. */
    private static final String ALWAYS_HIDDEN = "FALSE";

    private final DocFieldOptionService optionService;

    /**
     * @param storedAttrs giá trị đã lưu của chứng từ đang sửa; rỗng khi tạo mới
     * @param direction   chiều của chứng từ (dto có thể chưa mang khi sửa)
     * @param edit        {@code true} = sửa bản đã có
     */
    public void apply(DocTypeConfigDto config, DocHeaderDto dto, Map<String, String> storedAttrs,
                      String direction, boolean edit) {
        apply(config, dto, storedAttrs, direction, edit, false);
    }

    /**
     * @param clearHidden ACTION_POLICY {@code clearHiddenOnSave}: khi sửa, trường đang ẩn theo điều kiện bị XOÁ giá trị đã
     *                    lưu thay vì giữ (vd QDNH đổi Loại văn bản ⇒ xoá khối Thông tin bổ sung — quan-ly-van-ban.md)
     */
    public void apply(DocTypeConfigDto config, DocHeaderDto dto, Map<String, String> storedAttrs,
                      String direction, boolean edit, boolean clearHidden) {
        List<DocTypeFieldConfigDto> fields = config.getFields();
        if (fields == null || fields.isEmpty()) {
            return;
        }
        dropHiddenFields(fields, dto, storedAttrs, direction, edit, clearHidden);
        dropReadonlyFields(config.getCode(), fields, dto, storedAttrs, direction, edit);
        if (!edit) {
            applyDefaults(config.getCode(), fields, dto, direction);
        }
    }

    /**
     * Trường đang ẩn theo {@code VISIBLE_WHEN} không áp dụng cho chứng từ (vd ô kiểm kê khi Loại QĐ khác) ⇒ bỏ khỏi
     * {@code attrs}: tạo mới không sinh dòng DOC_ATTR, sửa giữ nguyên giá trị đã lưu. {@code FALSE} (luôn ẩn) là ô
     * hệ thống giữ dữ liệu (vị trí lô, tổng lưới…) nên giữ lại. {@code clearHidden} + sửa ⇒ ghi rỗng (xoá giá trị đã lưu).
     */
    private static void dropHiddenFields(List<DocTypeFieldConfigDto> fields, DocHeaderDto dto,
                                         Map<String, String> storedAttrs, String direction, boolean edit,
                                         boolean clearHidden) {
        Map<String, String> attrs = dto.getAttrs();
        if (attrs == null || attrs.isEmpty()) {
            return;
        }
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, merge(storedAttrs, attrs), direction, edit);
        for (DocTypeFieldConfigDto field : fields) {
            String expr = field.getVisibleWhen();
            boolean conditional = !isBlank(expr) && !ALWAYS_HIDDEN.equalsIgnoreCase(expr.trim());
            if (conditional && attrs.containsKey(field.getFieldKey())
                    && !DocFieldExpressionEvaluator.isVisible(expr, ctx)) {
                if (clearHidden && edit) {
                    log.info("Xoá trường không áp dụng (ẩn theo VISIBLE_WHEN, clearHiddenOnSave): {}", field.getFieldKey());
                    attrs.put(field.getFieldKey(), "");
                } else {
                    log.info("Bỏ trường không áp dụng (ẩn theo VISIBLE_WHEN): {}", field.getFieldKey());
                    attrs.remove(field.getFieldKey());
                }
            }
        }
    }

    private void dropReadonlyFields(String docTypeCode, List<DocTypeFieldConfigDto> fields, DocHeaderDto dto,
                                    Map<String, String> storedAttrs, String direction, boolean edit) {
        Map<String, String> attrs = dto.getAttrs();
        if (attrs == null || attrs.isEmpty()) {
            return;
        }
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, merge(storedAttrs, attrs), direction, edit);
        for (DocTypeFieldConfigDto field : fields) {
            dropIfReadonly(docTypeCode, field, attrs, ctx, edit);
        }
    }

    /** Bỏ giá trị client gửi cho một trường đang khoá (READONLY_WHEN); trường không khai điều kiện hoặc client không gửi thì giữ. */
    private void dropIfReadonly(String docTypeCode, DocTypeFieldConfigDto field, Map<String, String> attrs,
                                Map<String, String> ctx, boolean edit) {
        String expr = field.getReadonlyWhen();
        if (expr == null || expr.isBlank() || !attrs.containsKey(field.getFieldKey())) {
            return;
        }
        if (DocFieldExpressionEvaluator.isAlways(expr)) {
            // SOURCE_VALUE() + ALWAYS: bản đã lưu giữ nguyên; bản mới được tính lại từ nguồn tin cậy.
            if (DocFieldExpressionEvaluator.isSourceDefault(field.getDefaultExpr())) {
                attrs.remove(field.getFieldKey());
            }
            return;
        }
        if (DocFieldExpressionEvaluator.isReadonly(expr, ctx)) {
            if (!edit && keepsSourceValue(docTypeCode, field, attrs, ctx)) {
                return;
            }
            log.info("Bỏ giá trị client gửi cho trường đang khoá theo READONLY_WHEN: {}", field.getFieldKey());
            attrs.remove(field.getFieldKey());
        }
    }

    /**
     * Tạo mới, ô {@code SOURCE_VALUE()} khoá theo ĐIỀU KIỆN mà giá trị client gửi NẰM TRONG nguồn của ô ⇒ giữ. Nguồn trả
     * nhiều dòng thì {@link #sourceDefault} không chọn được (để trống) nên ô bắt buộc không bao giờ lưu được — vd BCKQ
     * nhập: Số QĐ cấp thực hiện do cây điền + khoá (bao-cao-ket-qua.md:24), nguồn = các QĐ nhập đã duyệt. Giá trị ngoài
     * nguồn vẫn bị bỏ như cũ, nên client không đặt được giá trị tuỳ ý cho ô khoá.
     */
    private boolean keepsSourceValue(String docTypeCode, DocTypeFieldConfigDto field, Map<String, String> attrs,
                                     Map<String, String> ctx) {
        String value = attrs.get(field.getFieldKey());
        if (docTypeCode == null || isBlank(value) || !DocFieldExpressionEvaluator.isSourceDefault(field.getDefaultExpr())) {
            return false;
        }
        try {
            return optionService.containsOption(docTypeCode, field.getFieldKey(), ctx, value);
        } catch (RuntimeException e) {
            log.warn("Không kiểm được giá trị ô khoá {} trong nguồn: {}", field.getFieldKey(), e.getMessage());
            return false;
        }
    }

    private void applyDefaults(String docTypeCode, List<DocTypeFieldConfigDto> fields, DocHeaderDto dto, String direction) {
        Map<String, String> attrs = dto.getAttrs();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, attrs, direction, false);
        for (DocTypeFieldConfigDto field : fields) {
            String expr = field.getDefaultExpr();
            if (expr == null || expr.isBlank() || !isBlank(ctx.get(field.getFieldKey()))) {
                continue;
            }
            Optional<String> value = DocFieldExpressionEvaluator.isSourceDefault(expr)
                    ? sourceDefault(docTypeCode, field.getFieldKey(), ctx)
                    : DocFieldExpressionEvaluator.evalDefault(expr, ctx, dto.getGridAttrs());
            if (value.isPresent()) {
                if (attrs == null) {
                    attrs = new LinkedHashMap<>();
                    dto.setAttrs(attrs);
                }
                attrs.put(field.getFieldKey(), value.get());
                ctx.put(field.getFieldKey(), value.get()); // ô sau có thể sao chép ô vừa được điền
            }
        }
    }

    /** Chỉ một kết quả xác định mới được dùng làm mặc định; không chọn tuỳ ý dòng đầu. */
    private Optional<String> sourceDefault(String docTypeCode, String fieldKey, Map<String, String> ctx) {
        List<DocFieldOptionDto> options = optionService.getOptions(docTypeCode, fieldKey, null, ctx);
        return options.size() == 1 ? Optional.ofNullable(options.get(0).getValue()).filter(v -> !v.isBlank())
                : Optional.empty();
    }

    private static Map<String, String> merge(Map<String, String> stored, Map<String, String> sent) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (stored != null) {
            merged.putAll(stored);
        }
        merged.putAll(sent);
        return merged;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
