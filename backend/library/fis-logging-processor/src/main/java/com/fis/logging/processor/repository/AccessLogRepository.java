package com.fis.logging.processor.repository;

import com.fis.logging.processor.entity.AccessLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository MongoDB cho {@link AccessLog} (vết truy cập nhẹ).
 *
 * <p>Bổ sung các derived query phục vụ thống kê Dashboard (S12): đếm theo khoảng thời gian
 * và nạp danh sách truy cập gần nhất. Đây là truy vấn ĐỌC, không thay đổi cấu trúc collection.</p>
 *
 * @since 30/06/2026
 */
@Repository
public interface AccessLogRepository extends MongoRepository<AccessLog, String> {

    // Đếm số lượt truy cập trong khoảng [from, to) - phục vụ ô "truy cập hôm nay" và biểu đồ theo ngày (S12).
    // Dùng @Query thay vì derived name: range trên cùng 1 field không thể diễn đạt bằng "...And..."
    // (Spring Data sẽ tạo 2 Criteria trùng key accessTime -> InvalidMongoDbApiUsageException).
    @Query(value = "{ 'accessTime': { $gte: ?0, $lt: ?1 } }", count = true)
    long countByAccessTimeGreaterThanEqualAndAccessTimeLessThan(LocalDateTime from, LocalDateTime to);

    // Đếm số lượt truy cập từ mốc thời gian trở đi - phục vụ ô "truy cập 7 ngày qua" (S12)
    long countByAccessTimeGreaterThanEqual(LocalDateTime from);

    // Nạp danh sách truy cập gần nhất (sắp theo accessTime giảm dần) - bảng "Hoạt động gần đây" (S12)
    List<AccessLog> findByOrderByAccessTimeDesc(Pageable pageable);
}
