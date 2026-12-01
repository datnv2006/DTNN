package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocRegister;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository màn "Quản lý chứng thư" (DOC_REGISTER).
 *
 * <p>Phần sau cùng là các câu ĐỌC bảng đồng bộ/danh mục dùng chung ({@code SYNC_*}, {@code AP_DOMAIN}) bằng native query:
 * theo {@code backend/CLAUDE.md §1b} service này không nhân bản entity của bảng không thuộc mình, và
 * {@code PersistenceConfig} chỉ quét {@code com.fis.inventory.repository} nên repository của module {@code common} không
 * dùng được ở đây. Mỗi câu chỉ lấy đúng các cột cần, trả {@code Object[]} theo thứ tự cột ghi ở Javadoc.</p>
 */
@Repository
public interface DocRegisterRepository extends BaseRepository<DocRegister, Long> {

    // ---------------------------------------------------------------------------------------------------------------
    // Kiểm trùng Số chứng thư (md 6-Quan-ly-chung-thu.md dòng 78: không được trùng bản ghi khác, KỂ CẢ Hết hiệu lực)
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Có chứng thư nào đã dùng số này chưa — so khớp KHÔNG phân biệt hoa/thường và bỏ khoảng trắng 2 đầu.
     *
     * @param docNo số đã {@code trim().toUpperCase()} ở nơi gọi
     */
    @Query("select count(r) > 0 from DocRegister r where upper(trim(r.docNo)) = :docNo")
    boolean existsByDocNoNormalized(@Param("docNo") String docNo);

    /** Như {@link #existsByDocNoNormalized} nhưng bỏ qua chính bản ghi đang sửa. */
    @Query("select count(r) > 0 from DocRegister r where upper(trim(r.docNo)) = :docNo and r.docRegisterId <> :id")
    boolean existsByDocNoNormalizedAndIdNot(@Param("docNo") String docNo, @Param("id") Long id);

    /** Chứng thư mang số này (cùng cách so của {@link #existsByDocNoNormalized}) — nhập từ file ghi đè bản ghi tìm được. */
    @Query("select r from DocRegister r where upper(trim(r.docNo)) = :docNo order by r.docRegisterId")
    List<DocRegister> findByDocNoNormalized(@Param("docNo") String docNo);

    // ---------------------------------------------------------------------------------------------------------------
    // Số liệu cho cây Loại hàng / Tên hàng và ô lọc Gói thầu
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Số chứng thư của MỘT Chi cục theo (Loại hàng, Tên hàng) — trả [GOODS_CATEGORY_ID, GOODS_ID, COUNT]. Đếm MỌI trạng
     * thái. Chỉ Chi cục của người đăng nhập (anh Tú A7).
     */
    @Query("select r.goodsCategoryId, r.goodsId, count(r) from DocRegister r where r.orgUnitId = :orgUnitId "
            + "group by r.goodsCategoryId, r.goodsId")
    List<Object[]> countGroupByCategoryAndGoods(@Param("orgUnitId") Long orgUnitId);

    /**
     * Gói thầu đang có trong dữ liệu — nguồn ô lọc nâng cao "Gói thầu" (md dòng 29).
     *
     * <p>CHỈ lọc {@code is not null}, KHÔNG so với chuỗi rỗng: Oracle coi {@code ''} là NULL nên {@code <> ''} luôn UNKNOWN
     * và câu trả về 0 dòng (H2 thì không — test H2 không bắt được). Service chuẩn hóa ô trống thành null trước khi lưu.</p>
     */
    @Query("select distinct r.bidPackage from DocRegister r where r.orgUnitId = :orgUnitId and r.bidPackage is not null")
    List<String> findDistinctBidPackages(@Param("orgUnitId") Long orgUnitId);

    // ---------------------------------------------------------------------------------------------------------------
    // Đọc bảng đồng bộ / danh mục dùng chung (CHỈ ĐỌC)
    // ---------------------------------------------------------------------------------------------------------------

    /** Hợp đồng còn hiệu lực — trả [CONTRACT_NO, CONTRACT_SIGN_DATE], hợp đồng ký gần nhất lên đầu. */
    @Query(value = "SELECT CONTRACT_NO, CONTRACT_SIGN_DATE FROM SYNC_CONTRACT WHERE STATUS = 1 "
            + "ORDER BY CONTRACT_SIGN_DATE DESC NULLS LAST, CONTRACT_NO", nativeQuery = true)
    List<Object[]> findContractOptions();

    /** Một hợp đồng theo Số hợp đồng (UNIQUE) — trả [CONTRACT_NO, CONTRACT_SIGN_DATE, STATUS]; rỗng nếu không có. */
    @Query(value = "SELECT CONTRACT_NO, CONTRACT_SIGN_DATE, STATUS FROM SYNC_CONTRACT WHERE CONTRACT_NO = :contractNo",
            nativeQuery = true)
    List<Object[]> findContractByNo(@Param("contractNo") String contractNo);

    /** Nhà cung cấp còn hiệu lực — trả [SUPPLIER_ID, SUPPLIER_CODE, SUPPLIER_NAME]. */
    @Query(value = "SELECT SUPPLIER_ID, SUPPLIER_CODE, SUPPLIER_NAME FROM SYNC_SUPPLIER WHERE STATUS = 1 "
            + "ORDER BY SUPPLIER_NAME", nativeQuery = true)
    List<Object[]> findSupplierOptions();

    /** Tên nhà cung cấp theo LÔ (mọi trạng thái) — trả [SUPPLIER_ID, SUPPLIER_NAME]; danh sách phân trang chỉ tốn 1 query. */
    @Query(value = "SELECT SUPPLIER_ID, SUPPLIER_NAME FROM SYNC_SUPPLIER WHERE SUPPLIER_ID IN (:ids)", nativeQuery = true)
    List<Object[]> findSuppliersByIds(@Param("ids") Collection<Long> ids);

    /**
     * Một nhà cung cấp còn hiệu lực theo id — trả [SUPPLIER_ID]; rỗng nếu không có/đã hết hiệu lực.
     *
     * <p>Kiểu phần tử là {@code Number}, KHÔNG phải {@code Long}: native query một cột trên Oracle trả {@code BigDecimal} và
     * Spring Data không đổi kiểu từng phần tử của List — khai {@code List<Long>} thì lúc ép sang Long sẽ ClassCastException
     * (Mockito/H2 không thấy vì trả Long thật).</p>
     */
    @Query(value = "SELECT SUPPLIER_ID FROM SYNC_SUPPLIER WHERE SUPPLIER_ID = :id AND STATUS = 1", nativeQuery = true)
    List<Number> findActiveSupplierId(@Param("id") Long id);

    /** Danh mục dùng chung loại {@code :type} còn hiệu lực — trả [CODE, NAME]. */
    @Query(value = "SELECT CODE, NAME FROM AP_DOMAIN WHERE TYPE = :type AND STATUS = 1", nativeQuery = true)
    List<Object[]> findApDomainOptions(@Param("type") String type);

    /** Danh mục dùng chung loại {@code :type}, MỌI trạng thái — trả [CODE, NAME, STATUS] (tên loại đã Hết hiệu lực vẫn hiện). */
    @Query(value = "SELECT CODE, NAME, STATUS FROM AP_DOMAIN WHERE TYPE = :type", nativeQuery = true)
    List<Object[]> findApDomainAll(@Param("type") String type);

    /**
     * Đơn vị công tác của tài khoản — trả [ORG_UNIT_ID, WAREHOUSE_ID]; rỗng nếu tài khoản chưa đồng bộ.
     * So khớp không phân biệt hoa/thường như {@code DocSignatureRepository.findFullName}.
     */
    @Query(value = "SELECT ORG_UNIT_ID, WAREHOUSE_ID FROM SYNC_USER WHERE UPPER(USERNAME) = UPPER(:username)",
            nativeQuery = true)
    List<Object[]> findUserOrgInfo(@Param("username") String username);

    /** Họ tên của tài khoản (chân "NGƯỜI LẬP BIỂU" của file xuất) — cùng cách {@code DocSignatureRepository.findFullName}. */
    @Query(value = "SELECT MAX(FULL_NAME) FROM SYNC_USER WHERE UPPER(USERNAME) = UPPER(:username)", nativeQuery = true)
    String findUserFullName(@Param("username") String username);

    /** Một đơn vị — trả [ORG_UNIT_ID, NAME, PARENT_ID, ORG_LEVEL, WAREHOUSE_ID]; rỗng nếu không có. */
    @Query(value = "SELECT ORG_UNIT_ID, NAME, PARENT_ID, ORG_LEVEL, WAREHOUSE_ID FROM SYNC_ORG_UNIT "
            + "WHERE ORG_UNIT_ID = :id", nativeQuery = true)
    List<Object[]> findOrgUnitById(@Param("id") Long id);

    /** Tên đơn vị theo LÔ — trả [ORG_UNIT_ID, NAME]. */
    @Query(value = "SELECT ORG_UNIT_ID, NAME FROM SYNC_ORG_UNIT WHERE ORG_UNIT_ID IN (:ids)", nativeQuery = true)
    List<Object[]> findOrgUnitNames(@Param("ids") Collection<Long> ids);

    /** Đơn vị Chi cục còn hiệu lực gắn với một nút kho — trả [ORG_UNIT_ID]; dùng khi tài khoản chỉ có kho, không có đơn vị. */
    @Query(value = "SELECT ORG_UNIT_ID FROM SYNC_ORG_UNIT WHERE ORG_LEVEL = 'CHI_CUC' AND STATUS = 1 "
            + "AND WAREHOUSE_ID = :warehouseId ORDER BY ORG_UNIT_ID", nativeQuery = true)
    List<Number> findChiCucByWarehouse(@Param("warehouseId") Long warehouseId);
}
