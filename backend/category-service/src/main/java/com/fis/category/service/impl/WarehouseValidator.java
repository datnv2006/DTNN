package com.fis.category.service.impl;

import com.fis.category.dto.WarehouseDto;
import com.fis.category.entity.Warehouse;
import com.fis.category.repository.WarehouseRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import com.fis.datapermission.context.DataScopeContext;

import java.math.BigDecimal;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class WarehouseValidator {
    private static final ZoneId WAREHOUSE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_CODE_LENGTH = 30;
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_ADDRESS_LENGTH = 500;
    private static final int MAX_USAGE_STATE_LENGTH = 30;
    private static final int MAX_STRUCTURE_TYPE_LENGTH = 50;
    private static final int MAX_CAPACITY_LENGTH = 50;
    private static final int MAX_TECH_CONDITION_LENGTH = 20;
    private static final int MAX_KEEPER_LENGTH = 100;
    private static final int MAX_LOT_OCCUPANCY_LENGTH = 30;
    private static final int MAX_PROVINCE_LENGTH = 100;
    private static final int MAX_CLOB_UI_LENGTH = 2000;
    private static final int DECIMAL_PRECISION = 12;
    private static final int AREA_SCALE = 2;
    private static final int CAPACITY_PRECISION = 18;
    private static final int CAPACITY_SCALE = 3;
    private static final int GPS_SCALE = 6;
    private static final int MIN_COMPLETION_YEAR = 1900;

    static final String LEVEL_DEPT = "DEPT";
    private static final String LEVEL_BUILDING = "BUILDING";
    private static final String LEVEL_COMPARTMENT = "COMPARTMENT";
    private static final String DESIGN_CAPACITY_REQUIRED_MESSAGE_KEY =
            "warehouse.validation.designCapacity.required";

    /** Mã kho: chữ hoa không dấu, số, gạch dưới, gạch ngang và dấu chấm (spec 004 FR-090). */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_.-]+$");
    private static final List<String> LEVEL_ORDER = List.of(
            LEVEL_DEPT, "BRANCH", "SITE", LEVEL_BUILDING, LEVEL_COMPARTMENT, "LOT");    private static final List<String> USAGE_STATES = List.of(
            "Đang sử dụng", "Tạm ngừng", "Đã đóng");
    private static final List<String> STRUCTURE_TYPES = List.of(
            "Kho cuốn kiên cố", "Kho bán kiên cố", "Kho khung thép mái tôn", "Kho lạnh", "Kho silo");
    private static final List<String> LOT_OCCUPANCIES = List.of(
            "Trống", "Đang chứa hàng", "Đang bảo dưỡng");

    private final WarehouseRepository repository;
    private final MessageHelper messageHelper;

    /** Chuẩn hóa mã, tên, cấp kho và các nhãn phân loại trước khi kiểm tra hoặc lưu. */
    public void normalize(WarehouseDto dto) {
        if (dto.getCode() != null) {
            dto.setCode(dto.getCode().trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT));
        }
        if (dto.getName() != null) dto.setName(dto.getName().trim());
        if (dto.getWhLevel() != null) dto.setWhLevel(dto.getWhLevel().trim().toUpperCase(Locale.ROOT));
        dto.setUsageState(usageStateLabel(dto.getUsageState()));
        dto.setStructureType(structureTypeLabel(dto.getStructureType()));
        normalizeLotOccupancy(dto);
    }

    /** Chuẩn hóa nhãn trạng thái ngăn/lô trong DTO. */
    public void normalizeLotOccupancy(WarehouseDto dto) {
        dto.setLotOccupancy(lotOccupancyLabel(dto.getLotOccupancy()));
    }

    /**
     * Đổi mã trạng thái ngăn/lô về NHÃN tiếng Việt — đúng cách đã làm cho
     * {@link #usageStateLabel} và {@link #structureTypeLabel}.
     *
     * <p>Thêm 2026-09-17: trước đó {@code normalizeLotOccupancy} chỉ {@code trim()}, là trường
     * DUY NHẤT trong 3 trường phân loại của kho không có bộ đổi nhãn. Hệ quả đo được trên DB
     * DEV: cột {@code LOT_OCCUPANCY} lẫn 3 hệ giá trị — nhãn tiếng Việt ('Đang chứa hàng',
     * 'Trống'), và cả rác ('Chx Hoạt Động').</p>
     *
     * <p>Nhãn đích lấy theo prototype (`Danh-muc-kho/script.js` — `TRANG_THAI_NL_OPTIONS`).</p>
     */
    String lotOccupancyLabel(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        return switch (normalized.toUpperCase(Locale.ROOT)) {
            case "EMPTY", "TRONG", "TRỐNG" -> "Trống";
            case "OCCUPIED", "DANGCHUA", "ĐANG CHỨA HÀNG" -> "Đang chứa hàng";
            case "MAINTENANCE", "BAODUONG", "ĐANG BẢO DƯỠNG" -> "Đang bảo dưỡng";
            default -> normalized;
        };
    }

    /** Chuẩn hóa mã cấp kho và báo lỗi nếu cấp không thuộc cây kho được hỗ trợ. */
    public String validateLevel(String level) {
        String normalized = level == null ? "" : level.trim().toUpperCase(Locale.ROOT);
        if (!LEVEL_ORDER.contains(normalized)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.level.invalid"));
        }
        return normalized;
    }

    /** Kiểm tra các trường chung, giới hạn dữ liệu số và trạng thái của kho. */
    public void validateCommon(WarehouseDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.code.required"));
        }
        if (!CODE_PATTERN.matcher(dto.getCode()).matches()) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.code.pattern"));
        }
        validateMaxLength(dto.getCode(), MAX_CODE_LENGTH, "warehouse.validation.code.maxLength");
        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.name.required"));
        }
        validateMaxLength(dto.getName(), MAX_NAME_LENGTH, "warehouse.validation.name.maxLength");
        validateMaxLength(dto.getAddress(), MAX_ADDRESS_LENGTH, "warehouse.validation.address.maxLength");
        validateMaxLength(dto.getUsageState(), MAX_USAGE_STATE_LENGTH,
                "warehouse.validation.usageState.maxLength");
        validateMaxLength(dto.getStructureType(), MAX_STRUCTURE_TYPE_LENGTH,
                "warehouse.validation.structureType.maxLength");
        validateMaxLength(dto.getCapacity(), MAX_CAPACITY_LENGTH, "warehouse.validation.capacity.maxLength");
        validateMaxLength(dto.getTechCondition(), MAX_TECH_CONDITION_LENGTH,
                "warehouse.validation.techCondition.maxLength");
        validateMaxLength(dto.getKeeper(), MAX_KEEPER_LENGTH, "warehouse.validation.keeper.maxLength");
        validateMaxLength(dto.getLotOccupancy(), MAX_LOT_OCCUPANCY_LENGTH,
                "warehouse.validation.lotOccupancy.maxLength");
        validateMaxLength(dto.getProvince(), MAX_PROVINCE_LENGTH, "warehouse.validation.province.maxLength");
        validateMaxLength(dto.getPreservationCondition(), MAX_CLOB_UI_LENGTH,
                "warehouse.validation.preservationCondition.maxLength");
        validateMaxLength(dto.getNote(), MAX_CLOB_UI_LENGTH, "warehouse.validation.note.maxLength");

        validateDecimal(dto.getBuildArea(), DECIMAL_PRECISION, AREA_SCALE,
                "warehouse.validation.buildArea.precision");
        validateDecimal(dto.getDesignCapacity(), CAPACITY_PRECISION, CAPACITY_SCALE,
                "warehouse.validation.designCapacity.precision");
        validateDecimal(dto.getUsableCapacity(), CAPACITY_PRECISION, CAPACITY_SCALE,
                "warehouse.validation.usableCapacity.precision");
        requireNonNegative(dto.getDesignCapacity(), "warehouse.validation.designCapacity.nonNegative");
        requireNonNegative(dto.getDesignCapacityArea(), "warehouse.validation.designCapacityArea.nonNegative");
        requireNonNegative(dto.getUsableCapacity(), "warehouse.validation.usableCapacity.nonNegative");
        validateDecimal(dto.getDesignCapacityArea(), CAPACITY_PRECISION, AREA_SCALE,
                "warehouse.validation.designCapacityArea.precision");
        validateDecimal(dto.getUsableCapacityArea(), CAPACITY_PRECISION, AREA_SCALE,
                "warehouse.validation.usableCapacityArea.precision");
        requireNonNegative(dto.getUsableCapacityArea(), "warehouse.validation.usableCapacityArea.nonNegative");
        validateDecimal(dto.getArea(), DECIMAL_PRECISION, AREA_SCALE,
                "warehouse.validation.area.precision");
        validateDecimal(dto.getGpsLongitude(), DECIMAL_PRECISION, GPS_SCALE,
                "warehouse.validation.gpsLongitude.precision");
        validateDecimal(dto.getGpsLatitude(), DECIMAL_PRECISION, GPS_SCALE,
                "warehouse.validation.gpsLatitude.precision");
        validateCompletionYear(dto.getCompletionYear());

        validateLevel(dto.getWhLevel());
        if (dto.getStatus() != null && dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.status.invalid"));
        }
    }

    /** Kiểm tra các trường bắt buộc riêng theo cấp kho trong DTO. */
    public void validateFieldsByLevel(WarehouseDto dto) {
        String level = validateLevel(dto.getWhLevel());
        switch (level) {
            case "DEPT", "BRANCH", "SITE" -> {
                // Tên và mã đã được kiểm tra ở validateCommon; ba cấp này không có trường riêng bắt buộc thêm.
            }
            case LEVEL_BUILDING -> {
                require(dto.getStructureType(), "warehouse.validation.structureType.required");
                requirePositive(dto.getBuildArea(), "warehouse.validation.buildArea.required");
                requireCapacities(dto);
                require(dto.getTechCondition(), "warehouse.validation.techCondition.required");
            }
            case LEVEL_COMPARTMENT -> {
                requirePositive(dto.getArea(), "warehouse.validation.area.required");
                requireCapacities(dto);
                require(dto.getLotOccupancy(), "warehouse.validation.occupancy.required");
                validateLotOccupancy(dto.getLotOccupancy());
            }
            case "LOT" -> {
                requireCapacities(dto);
                require(dto.getLotOccupancy(), "warehouse.validation.occupancy.required");
                validateLotOccupancy(dto.getLotOccupancy());
            }
            default -> throw new ValidationException(
                    messageHelper.getMessage("warehouse.validation.level.invalid"));
        }
    }

    /** Đảm bảo kho có kho cha đang hoạt động và cấp của cha đứng ngay trước cấp hiện tại. */
    public void validateLevelAgainstParent(WarehouseDto dto) {
        int levelIndex = LEVEL_ORDER.indexOf(dto.getWhLevel());
        if (dto.getParentId() == null) {
            if (levelIndex != 0) {
                throw new ValidationException(messageHelper.getMessage("warehouse.validation.level.rootMustBeDept"));
            }
            return;
        }
        Warehouse parent = repository.findById(dto.getParentId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("warehouse.validation.parent.notFound")));
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.parent.inactive"));
        }
        validateChildOfParent(dto.getWhLevel(), parent);
    }

    /**
     * Luật cấp con theo cấp cha: dưới nút Bộ chỉ có Cục (E-03); Cục chỉ nằm dưới nút Bộ hoặc không có cha (E-04);
     * Nhà kho nhận thêm cha là Nhà kho (FR-110); các cấp còn lại phải đứng ngay sau cấp cha.
     */
    void validateChildOfParent(String childLevel, Warehouse parent) {
        if (WarehouseMinistryResolver.isMinistryNode(parent)) {
            if (!LEVEL_DEPT.equals(childLevel)) {
                throw new ValidationException(messageHelper.getMessage("warehouse.validation.ministry.childMustBeDept"));
            }
            return;
        }
        if (LEVEL_DEPT.equals(childLevel)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.ministry.deptParentMustBeMinistry"));
        }
        // Nhà kho có thể nằm trong Nhà kho (spec 004 FR-110, D17); các cấp khác đứng ngay sau cấp cha
        if (LEVEL_BUILDING.equals(childLevel) && LEVEL_BUILDING.equals(parent.getWhLevel())) {
            return;
        }
        if (LEVEL_ORDER.indexOf(childLevel) != LEVEL_ORDER.indexOf(parent.getWhLevel()) + 1) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.level.mismatch"));
        }
    }

    /** Ngăn thay đổi cấp kho hoặc kho cha sau khi bản ghi đã được tạo. */
    public void validateImmutableHierarchy(Warehouse existing, String newLevel, Long newParentId) {
        // Objects.equals: nút Bộ có WH_LEVEL null, equals trực tiếp sẽ ném NPE
        if (!Objects.equals(existing.getWhLevel(), newLevel)
                || !Objects.equals(existing.getParentId(), newParentId)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.hierarchy.immutable"));
        }
    }

    /** Tìm kho cha theo mã và kiểm tra trạng thái, cấp cha khi nhập dữ liệu từ Excel. */
    public Warehouse validateParentByCode(String parentCode, String childLevel) {
        int levelIndex = LEVEL_ORDER.indexOf(childLevel);
        if (levelIndex == 0) {
            return null;
        }
        if (parentCode == null || parentCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.parent.required"));
        }
        String normalizedCode = parentCode.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        Warehouse parent = DataScopeContext.runUnscoped(() -> repository.findByCode(normalizedCode).orElse(null));
        if (parent == null) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.parent.notFound", normalizedCode));
        }
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.parent.inactive"));
        }
        validateChildOfParent(childLevel, parent);
        return parent;
    }

    /** Báo lỗi theo message key khi chuỗi bắt buộc bị thiếu hoặc rỗng. */
    private void require(String value, String messageKey) {
        if (ValidationUtils.isNullOrEmpty(value)) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Báo lỗi nếu giá trị số bắt buộc không lớn hơn 0. */
    private void requirePositive(BigDecimal value, String messageKey) {
        if (value == null || value.signum() <= 0) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /**
     * 4 trường tích lượng bắt buộc của Nhà kho, Ngăn, Lô (spec 004 FR-101, E-18): không được để trống, được bằng 0
     * (BA chỉ ghi "Số, bắt buộc"; số âm đã chặn ở {@link #validateCommon}), thực tế không lớn hơn thiết kế cùng đơn vị.
     * Kiểm thiếu trước, so sánh sau, theo thứ tự trường trên biểu mẫu để lỗi nêu đúng trường đầu tiên sai.
     */
    private void requireCapacities(WarehouseDto dto) {
        requirePresent(dto.getDesignCapacity(), DESIGN_CAPACITY_REQUIRED_MESSAGE_KEY);
        requirePresent(dto.getDesignCapacityArea(), "warehouse.validation.designCapacityArea.required");
        requirePresent(dto.getUsableCapacity(), "warehouse.validation.usableCapacity.required");
        requirePresent(dto.getUsableCapacityArea(), "warehouse.validation.usableCapacityArea.required");
        requireNotExceeding(dto.getUsableCapacity(), dto.getDesignCapacity(),
                "warehouse.validation.usableCapacity.exceedsDesign");
        requireNotExceeding(dto.getUsableCapacityArea(), dto.getDesignCapacityArea(),
                "warehouse.validation.usableCapacityArea.exceedsDesign");
    }

    /** Báo lỗi khi giá trị số bắt buộc bị bỏ trống. */
    private void requirePresent(BigDecimal value, String messageKey) {
        if (value == null) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Báo lỗi khi tích lượng thực tế lớn hơn tích lượng thiết kế cùng đơn vị (bỏ qua nếu thiếu một trong hai). */
    private void requireNotExceeding(BigDecimal usable, BigDecimal design, String messageKey) {
        if (usable != null && design != null && usable.compareTo(design) > 0) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Báo lỗi khi giá trị số có giá trị âm. */
    private void requireNonNegative(BigDecimal value, String messageKey) {
        if (value != null && value.signum() < 0) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Kiểm tra độ dài chuỗi tối đa khi trường có giá trị. */
    private void validateMaxLength(String value, int maxLength, String messageKey) {
        if (value != null && value.length() > maxLength) {
            throw new ValidationException(messageHelper.getMessage(messageKey, maxLength));
        }
    }

    /** Kiểm tra số chữ số nguyên và thập phân theo precision, scale cho phép. */
    private void validateDecimal(BigDecimal value, int precision, int scale, String messageKey) {
        if (value == null) {
            return;
        }
        int integerDigits = Math.max(value.precision() - value.scale(), 0);
        int decimalDigits = Math.max(value.scale(), 0);
        if (integerDigits > precision - scale || decimalDigits > scale) {
            throw new ValidationException(messageHelper.getMessage(messageKey, precision - scale, scale));
        }
    }

    /** Đảm bảo năm hoàn thành nằm trong khoảng từ năm tối thiểu đến năm hiện tại. */
    private void validateCompletionYear(Integer completionYear) {
        int currentYear = Year.now(WAREHOUSE_ZONE).getValue();
        if (completionYear != null
                && (completionYear < MIN_COMPLETION_YEAR || completionYear > currentYear)) {
            throw new ValidationException(messageHelper.getMessage(
                    "warehouse.validation.completionYear.range", MIN_COMPLETION_YEAR, currentYear));
        }
    }

    /** Kiểm tra trạng thái ngăn/lô có giá trị và không vượt quá độ dài tối đa. */
    private void validateLotOccupancy(String value) {
        if (value == null || value.isBlank() || value.length() > MAX_LOT_OCCUPANCY_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("warehouse.validation.occupancy.invalid"));
        }
    }

    /** Chuyển mã trạng thái sử dụng của kho thành nhãn tiếng Việt chuẩn. */
    String usageStateLabel(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        return switch (normalized.toUpperCase(Locale.ROOT)) {
            case "IN_USE", "ĐANG SỬ DỤNG" -> "Đang sử dụng";
            case "SUSPENDED", "TẠM NGỪNG" -> "Tạm ngừng";
            case "CLOSED", "ĐÃ ĐÓNG" -> "Đã đóng";
            default -> normalized;
        };
    }

    /** Chuyển mã loại kết cấu kho thành nhãn tiếng Việt chuẩn. */
    String structureTypeLabel(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        return switch (normalized.toUpperCase(Locale.ROOT)) {
            case "KHO_CUON_KIEN_CO" -> "Kho cuốn kiên cố";
            case "KHO_BAN_KIEN_CO" -> "Kho bán kiên cố";
            case "KHO_KHUNG_THEP" -> "Kho khung thép mái tôn";
            case "KHO_LANH" -> "Kho lạnh";
            case "KHO_SILO" -> "Kho silo";
            default -> normalized;
        };
    }
}
