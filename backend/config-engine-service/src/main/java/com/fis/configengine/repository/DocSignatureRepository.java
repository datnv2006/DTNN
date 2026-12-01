package com.fis.configengine.repository;

import com.fis.configengine.entity.DocSignature;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository chữ ký chứng từ (DOC_SIGNATURE). Đọc theo chứng từ + vai trò để enrich danh sách.
 *
 * <p>⚠ Tên method LÀ câu truy vấn với Spring Data — sai tên cột thì ném
 * {@code PropertyReferenceException} lúc dựng context, KHÔNG phải lỗi biên dịch. Đổi cột của bảng
 * nào thì phải grep tên cột đó trong cả tên method của repository.</p>
 */
@Repository
public interface DocSignatureRepository extends BaseRepository<DocSignature, Long> {

    List<DocSignature> findByOwnerTableAndSignRoleAndOwnerIdIn(
            String ownerTable, String signRole, Collection<Long> ownerIds);

    /** Người dùng {@code createdBy} đã có dòng ký trên chứng từ (đã ký / từ chối một bước). */
    boolean existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase(String ownerTable, Long ownerId, String createdBy);

    /** Khối ký của MỘT chứng từ, theo thứ tự ký. */
    java.util.List<DocSignature> findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(
            String ownerTable, Long ownerId);

    /** Dòng ký của một vai trò trên một chứng từ — tối đa 1 dòng theo {@code UK_DOC_SIGNATURE_1}. */
    java.util.Optional<DocSignature> findFirstByOwnerTableAndOwnerIdAndSignRole(
            String ownerTable, Long ownerId, String signRole);

    /**
     * Lần ký số muộn nhất (dòng {@code SIGNED}; NULL coi như SIGNED — mặc định của cột) của từng chứng từ: mỗi phần tử
     * {@code [ownerId, max(signedAt)]}. Nguồn "ngày ký số" của cột Ngày xử lý trên danh sách.
     */
    @Query("select s.ownerId, max(s.signedAt) from DocSignature s where s.ownerTable = :ownerTable"
            + " and s.ownerId in :ownerIds and (s.signResult is null or s.signResult = 'SIGNED') group by s.ownerId")
    List<Object[]> lastSignedAt(@Param("ownerTable") String ownerTable, @Param("ownerIds") Collection<Long> ownerIds);

    /** Xoá sạch khối ký trước khi ghi lại — cơ chế thay-thế-toàn-bộ. */
    void deleteByOwnerTableAndOwnerId(String ownerTable, Long ownerId);

}
