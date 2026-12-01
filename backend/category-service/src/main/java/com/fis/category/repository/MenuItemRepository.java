package com.fis.category.repository;

import com.fis.category.entity.MenuItem;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * @author system
 * @since 2026-09-24
 */
@Repository
public interface MenuItemRepository extends BaseRepository<MenuItem, Long> {

    @Query("select case when count(m) > 0 then true else false end from MenuItem m where upper(m.menuCode) = upper(:menuCode)")
    boolean existsByMenuCode(@Param("menuCode") String menuCode);

    @Query("select case when count(m) > 0 then true else false end from MenuItem m where upper(m.menuCode) = upper(:menuCode) and m.menuItemId <> :id")
    boolean existsByMenuCodeAndIdNot(@Param("menuCode") String menuCode, @Param("id") Long id);

    @Query("select m from MenuItem m where upper(m.menuCode) = upper(:menuCode)")
    Optional<MenuItem> findByMenuCode(@Param("menuCode") String menuCode);

    @Query("select m from MenuItem m where (m.parentCode is null or m.parentCode = '') and (m.status is null or m.status = 1) order by m.sortOrder asc, m.menuCode asc")
    List<MenuItem> findRootGroups();

    @Query("select m from MenuItem m where upper(m.parentCode) = upper(:parentCode) order by m.sortOrder asc, m.menuCode asc")
    List<MenuItem> findByParentCode(@Param("parentCode") String parentCode);

    @Query("select count(m) from MenuItem m where upper(m.parentCode) = upper(:parentCode)")
    long countByParentCode(@Param("parentCode") String parentCode);

    @Query("select count(m) from MenuItem m where upper(m.parentCode) = upper(:parentCode) and (m.status is null or m.status = 1)")
    long countActiveChildrenByParentCode(@Param("parentCode") String parentCode);

    @Query("select m.menuCode from MenuItem m where upper(m.parentCode) = upper(:parentCode) and (m.status is null or m.status = 1) order by m.sortOrder asc, m.menuCode asc")
    List<String> findActiveChildCodesByParentCode(@Param("parentCode") String parentCode);

    @Query("select count(m) from MenuItem m where m.parentCode is null or m.parentCode = ''")
    long countRootGroups();
}
