package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.EquipmentMaintenancePart;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository Bộ phận thiết bị của hồ sơ bảo hành (EQUIPMENT_MAINTENANCE_PART). */
@Repository
public interface EquipmentMaintenancePartRepository extends BaseRepository<EquipmentMaintenancePart, Long> {

    /** Dòng bộ phận của nhiều hồ sơ, theo hồ sơ rồi STT — service tự chia lô vì Oracle giới hạn 1000 phần tử IN. */
    List<EquipmentMaintenancePart> findByEquipmentMaintenanceIdInOrderByEquipmentMaintenanceIdAscRowNoAscEquipmentMaintenancePartIdAsc(
            Collection<Long> equipmentMaintenanceIds);

    /**
     * Xóa mọi dòng bộ phận của 1 hồ sơ (câu DELETE chạy ngay). Dùng cho "thay toàn bộ dòng khi sửa" và khi xóa hồ sơ:
     * làm bằng DELETE thẳng thay vì orphanRemoval vì Hibernate flush INSERT trước DELETE.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM EquipmentMaintenancePart p WHERE p.equipmentMaintenanceId = :equipmentMaintenanceId")
    int deleteByMaintenanceId(@Param("equipmentMaintenanceId") Long equipmentMaintenanceId);
}
