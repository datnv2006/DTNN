package com.fis.inventory.service;

import com.fis.inventory.dto.OpeningStockDto;
import com.fis.inventory.dto.OpeningStockGoodsOptionDto;
import com.fis.inventory.dto.OpeningStockImportResultDto;
import com.fis.inventory.dto.OpeningStockMinistryNodeDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.model.request.OpeningStockFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Nghiệp vụ Tồn kho ban đầu của Bộ/Ngành (bảng OPENING_STOCK).
 * Đặc tả: 0-ton-kho-ban-dau-bo-nganh.md (BA xác nhận 26/10/2026).
 *
 * <p>Mỗi mặt hàng tại mỗi kho chỉ 1 bản ghi; Thời điểm chốt trong khoảng N ngày; bản ghi tạo quá M ngày bị khóa
 * Sửa/Xóa; xóa cứng.</p>
 */
public interface OpeningStockService {

    PageableResponse<OpeningStockDto> search(SearchRequest<OpeningStockFilterRequest> request);

    OpeningStockDto getById(Long id);

    OpeningStockDto create(OpeningStockDto dto);

    /** Chặn khi bản ghi gốc đã quá hạn M ngày. */
    OpeningStockDto update(OpeningStockDto dto);

    /** Xóa cứng; chặn khi bản ghi đã quá hạn M ngày. */
    void delete(Long id);

    /** Tham số N, M đang áp dụng — FE dùng để giới hạn DatePicker và hiển thị thông báo. */
    Map<String, Integer> getParams();

    /**
     * Mọi Bộ/Ngành (nút gốc cây kho) kèm cây kho của từng Bộ, cho combobox Bộ/Ngành và ô chọn Kho dự trữ.
     * Đọc BỎ QUA phân quyền dữ liệu kho: màn này đã trả bản ghi của mọi Bộ, nên danh sách lựa chọn phải đủ các Bộ đó.
     */
    List<OpeningStockMinistryNodeDto> getMinistries();

    /**
     * Danh mục hàng DTQG của một Bộ/Ngành (qua {@code GOODS_CATEGORY_MINISTRY}, loại hàng đang hoạt động) — đúng nguồn
     * mà kiểm tra khi Lưu dùng. {@code ministryId} null ⇒ mọi danh mục có ít nhất một Bộ quản lý (ô lọc "Tất cả").
     *
     * @param includeUsed {@code true} (ô LỌC ở danh sách) gộp thêm danh mục của các bản ghi tồn kho ĐÃ CÓ của Bộ đó,
     *                    để dropdown luôn khớp bảng dù dữ liệu cũ chưa ánh xạ; form Thêm/Sửa truyền {@code false}
     *                    vì khi Lưu chỉ danh mục được Bộ quản lý mới hợp lệ.
     */
    List<QualityOptionDto> getGoodsCategories(Long ministryId, boolean includeUsed);

    /**
     * Tên hàng (mọi cấp, đang hoạt động); {@code value} = GOODS_ID. Ánh xạ theo cả Bộ/Ngành và Danh mục hàng DTQG:
     * <ul>
     *   <li>{@code goodsCategoryId} có giá trị ⇒ hàng của danh mục đó;</li>
     *   <li>{@code goodsCategoryId} null ⇒ hàng của MỌI danh mục thuộc {@code ministryId} (null ⇒ mọi Bộ), tức tập danh
     *       mục mà {@link #getGoodsCategories} trả cho cùng {@code ministryId} / {@code includeUsed}.</li>
     * </ul>
     */
    List<OpeningStockGoodsOptionDto> getGoods(Long ministryId, Long goodsCategoryId, boolean includeUsed);

    /**
     * Kho dự trữ (phẳng, mọi cấp, đang dùng) của một Bộ/Ngành, ánh xạ theo Danh mục và Tên hàng: không chọn danh mục /
     * hàng ⇒ mọi nút trong cây của Bộ (kể cả nút gốc); có chọn ⇒ chỉ các kho ĐÃ CÓ tồn kho của hàng / danh mục đó.
     * {@code ministryId} null ⇒ kho của mọi Bộ. {@code value} = WAREHOUSE_ID, {@code code} = mã kho.
     */
    List<QualityOptionDto> getWarehouses(Long ministryId, Long goodsCategoryId, Long goodsId);

    /** Xuất Excel theo điều kiện lọc hiện tại (không phân trang). */
    byte[] exportList(SearchRequest<OpeningStockFilterRequest> request);

    /** File mẫu {@code bn-ton-kho_mau.xlsx}: sheet Mau + 4 sheet tham chiếu. */
    byte[] importTemplate();

    /** Nhập từ file — dòng lỗi bỏ qua, dòng hợp lệ vẫn nhập; có lỗi thì kèm file "kết quả nhập". */
    OpeningStockImportResultDto importFile(MultipartFile file);
}
