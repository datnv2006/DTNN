package com.fis.category.repository;

import com.fis.category.entity.DocFieldKey;
import com.fis.category.model.response.EndpointUsageRes;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * Tra "Dùng ở" của một điểm kết nối — 4 chỗ có thể trỏ vào {@code ITG_ENDPOINT.CODE}.
 *
 * <p>Mọi chỗ đều trỏ bằng MÃ chứ không phải khóa ngoại, nên không có ràng buộc nào của DB giữ cho
 * chúng đúng: đây là lý do màn hình phải hiện "Dùng ở", và là lý do không cho đổi mã điểm kết nối.
 *
 * <p>Repository đặt trên {@code DocFieldKey} nhưng câu JPQL tự nêu tên entity, nên tra được cả 4
 * bảng mà KHÔNG phải sửa repository của người khác (DocFieldKeyRepository, DocTypeFieldRepository…
 * là của màn Từ điển trường và Danh mục chứng từ).
 *
 * @author system
 * @since 2026-09-23
 */
public interface EndpointUsageRepository extends Repository<DocFieldKey, Long> {

    /** Khóa trường lấy danh sách chọn từ điểm này. */
    @Query("""
            select new com.fis.category.model.response.EndpointUsageRes('FIELD_KEY', f.fieldKey, f.labelVi)
            from DocFieldKey f
            where upper(f.sourceKind) = 'API' and upper(f.sourceRef) = upper(:code)
            order by f.fieldKey
            """)
    List<EndpointUsageRes> findFieldKeyUsage(@Param("code") String code);

    /** Trường của một loại chứng từ tự khai nguồn API riêng (đè nguồn của khóa trường). */
    @Query("""
            select distinct new com.fis.category.model.response.EndpointUsageRes('DOC_TYPE_FIELD', dt.code, dt.name)
            from DocTypeField tf, DocType dt
            where dt.docTypeId = tf.docTypeId
              and upper(tf.sourceKind) = 'API' and upper(tf.sourceRef) = upper(:code)
            order by dt.code
            """)
    List<EndpointUsageRes> findDocTypeFieldUsage(@Param("code") String code);

    /** Lưới nạp dòng từ điểm này. */
    @Query("""
            select distinct new com.fis.category.model.response.EndpointUsageRes('DOC_TYPE_GRID', dt.code, g.name)
            from DocTypeGrid g, DocType dt
            where dt.docTypeId = g.docTypeId
              and upper(g.sourceKind) = 'API' and upper(g.sourceRef) = upper(:code)
            order by dt.code
            """)
    List<EndpointUsageRes> findDocTypeGridUsage(@Param("code") String code);

    /** Chứng từ lấy dữ liệu bên thứ 3 để điền sẵn form. */
    @Query("""
            select distinct new com.fis.category.model.response.EndpointUsageRes('DOC_TYPE_LOOKUP', dt.code, dt.name)
            from DocTypeLookup lk, DocType dt
            where dt.docTypeId = lk.docTypeId
              and upper(lk.endpointCode) = upper(:code)
            order by dt.code
            """)
    List<EndpointUsageRes> findDocTypeLookupUsage(@Param("code") String code);

    // ----- Đếm cho cả trang danh sách: 4 query cho N dòng, không phải 4 query MỖI dòng ------------

    @Query("""
            select upper(f.sourceRef), count(f)
            from DocFieldKey f
            where upper(f.sourceKind) = 'API' and upper(f.sourceRef) in :codes
            group by upper(f.sourceRef)
            """)
    List<Object[]> countFieldKeyUsage(@Param("codes") Collection<String> codes);

    @Query("""
            select upper(tf.sourceRef), count(distinct tf.docTypeId)
            from DocTypeField tf
            where upper(tf.sourceKind) = 'API' and upper(tf.sourceRef) in :codes
            group by upper(tf.sourceRef)
            """)
    List<Object[]> countDocTypeFieldUsage(@Param("codes") Collection<String> codes);

    @Query("""
            select upper(g.sourceRef), count(distinct g.docTypeId)
            from DocTypeGrid g
            where upper(g.sourceKind) = 'API' and upper(g.sourceRef) in :codes
            group by upper(g.sourceRef)
            """)
    List<Object[]> countDocTypeGridUsage(@Param("codes") Collection<String> codes);

    @Query("""
            select upper(lk.endpointCode), count(distinct lk.docTypeId)
            from DocTypeLookup lk
            where upper(lk.endpointCode) in :codes
            group by upper(lk.endpointCode)
            """)
    List<Object[]> countDocTypeLookupUsage(@Param("codes") Collection<String> codes);
}
