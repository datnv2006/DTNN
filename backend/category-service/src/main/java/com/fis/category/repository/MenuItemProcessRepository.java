package com.fis.category.repository;

import com.fis.category.entity.MenuItemProcess;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * @author system
 * @since 2026-09-24
 */
@Repository
public interface MenuItemProcessRepository extends BaseRepository<MenuItemProcess, Long> {

    @Query("select p from MenuItemProcess p where upper(p.menuCode) = upper(:menuCode) order by p.sortOrder asc, p.menuItemProcessId asc")
    List<MenuItemProcess> findByMenuCode(@Param("menuCode") String menuCode);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from MenuItemProcess p where upper(p.menuCode) = upper(:menuCode)")
    void deleteByMenuCode(@Param("menuCode") String menuCode);

    @Query("select count(p) from MenuItemProcess p where upper(p.menuCode) = upper(:menuCode)")
    long countByMenuCode(@Param("menuCode") String menuCode);

    @Query("select p from MenuItemProcess p where upper(p.menuCode) in :menuCodes order by p.sortOrder asc")
    List<MenuItemProcess> findByMenuCodeIn(@Param("menuCodes") List<String> menuCodes);
}
