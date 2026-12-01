package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Dữ liệu TỰ ĐIỀN cho trang bìa Sổ theo dõi bảo quản khi người lập chọn Kho + Lô/Ngăn.
 *
 * <p>Đặc tả {@code So-bao-quan.md}: chọn Điểm kho → tự điền Họ tên thủ kho; chọn Kho + Lô/Ngăn →
 * tự điền Loại hàng / Số lượng / Thời gian nhập / Quy cách phẩm chất; Phương thức bảo quản tự điền
 * theo Kho.</p>
 *
 * <p>⚠ 4 ô suy từ khối kho ({@code STOCK_INVENTORY}, {@code STOCK_INVENTORY_DETAIL},
 * {@code STOCK_MOVEMENT}) hiện LUÔN RỖNG trên DEV: 3 bảng đó là bảng suy ra từ chứng từ và chưa có
 * code ghi (xem database/migrate-kho-260915.sql). Đo 2026-09-16: cả 3 bảng 0 dòng. Endpoint vẫn
 * trả về đúng cấu trúc, FE phải chấp nhận null và cho nhập tay tới khi khối kho có dữ liệu.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreservationStockInfoDto {

    /** Khóa tồn kho của (kho x mặt hàng) — lưu vào sổ để truy vết nguồn số liệu. */
    private Long stockInventoryId;

    private Long goodsId;
    private String goodsName;
    private Long goodsCategoryId;
    /** "Loại hàng" trên trang bìa: Thóc / Gạo / Muối. */
    private String goodsCategoryName;

    private BigDecimal qty;
    /** Mã ĐVT ({@code AP_DOMAIN TYPE='UNIT'}) của mặt hàng. */
    private String uom;
    /** Tên ĐVT để hiển thị. */
    private String uomName;

    /** Thời gian nhập = ngày duyệt phiếu nhập ĐẦU và CUỐI của lô hàng trong kho này. */
    private LocalDate importFromDate;
    private LocalDate importToDate;

    /** Quy cách phẩm chất — gộp các hạng chất lượng của lô, phân tách bằng "; ". */
    private String qualitySpec;

    /** Phương thức bảo quản khai trên nút Kho (WAREHOUSE.PRESERVATION_CONDITION). */
    private String preservationMethod;

    /**
     * Họ và tên thủ kho phụ trách, lấy từ nút kho gần nhất có khai (Lô/Ngăn → Kho → Điểm kho). Nút kho khai
     * tên đăng nhập thì đổi sang Họ tên theo tài khoản đồng bộ.
     */
    private String keeper;

    /** Chức danh của thủ kho: chức vụ trong tài khoản đồng bộ, không có thì "Thủ kho". Trống khi chưa khai thủ kho. */
    private String keeperPosition;

    /** Tên các cấp của cây kho, để FE hiện lại cho người dùng đối chiếu. */
    private String siteName;
    private String buildingName;
    private String binName;
}
