package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.MenuItemProcess;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Tra quy trình của một tổ hợp menu × loại hàng × hình thức (chỉ đọc). */
@Repository
public interface MenuItemProcessRepository extends BaseRepository<MenuItemProcess, Long> {

    /** Trục NULL khớp dòng khai NULL (menu không phân theo trục đó); UK(MENU_CODE, CATEGORY_CODE, METHOD) nên tối đa một dòng. */
    @Query("""
            SELECT p FROM MenuItemProcess p
            WHERE p.menuCode = :menuCode
              AND ((:categoryCode IS NULL AND p.categoryCode IS NULL) OR p.categoryCode = :categoryCode)
              AND ((:method IS NULL AND p.method IS NULL) OR p.method = :method)
              AND (p.status IS NULL OR p.status <> 0)
            """)
    Optional<MenuItemProcess> findActive(@Param("menuCode") String menuCode,
                                         @Param("categoryCode") String categoryCode,
                                         @Param("method") String method);

    /** Tra ngược: mục menu nào gom quy trình này (dựng đường dẫn mở chứng từ từ thông báo). */
    List<MenuItemProcess> findByProcessKeyOrderByMenuItemProcessIdAsc(String processKey);
}
