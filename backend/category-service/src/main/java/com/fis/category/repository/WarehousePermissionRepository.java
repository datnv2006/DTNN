package com.fis.category.repository;

import com.fis.category.entity.WarehousePermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Collection;
import java.util.List;

public interface WarehousePermissionRepository extends JpaRepository<WarehousePermission, Long> {
    List<WarehousePermission> findByWarehouseIdInOrderByIdAsc(Collection<Long> warehouseIds);

    interface Count {
        Long getWarehouseId();
        long getAssignedCount();
    }
    @Query("select p.warehouseId as warehouseId, count(p) as assignedCount from WarehousePermission p group by p.warehouseId")
    List<Count> countDirectByWarehouse();
}
