# Phân quyền kho trên chứng từ động (16/10/2026)

`DocWarehouseScope` áp quyền bắt buộc cho nguồn chọn SQL/API, nguồn dòng SQL và response
chi tiết (`/render`, `/business-minutes/{id}`). Danh tính chỉ lấy từ JWT `sub`; không có
quyền thì không có dữ liệu kho. Không cần bật `DATA_PERMISSION_RULE`.

- Quyền hiệu lực lấy từ `WAREHOUSE_PERMISSION`: trạng thái hoạt động, quyền xem hoặc
  tác động, kế thừa xuống các nút con còn hoạt động. Kho mồ côi/vòng lặp hoặc có cha
  ngừng hoạt động không được mở quyền. Chỉ giữ snapshot trong một request.
- Các ô `BRANCH_UNIT_ID`, `WAREHOUSE_ID`, `STOREHOUSE_ID`, `SAMPLING_SITE_ID`,
  `RECEIVER_WAREHOUSE_ID`, `DELIVERER_WAREHOUSE_ID` lấy giao giữa quyền và nội dung
  `DOC_NO` (không có nội dung thì theo `DECISION_NO`). Cấp cha được hiển thị để chọn
  Chi cục/Điểm kho, nhưng quyền cấp con không cho sửa dòng tổng hợp cấp cha.
- Nguồn số quyết định kiểm tra các dòng `SYNC_DECISION_DETAIL` hoặc dòng lưới của
  QĐ đã lưu. Có Điểm kho trên một dòng thì không dùng Chi cục để mở rộng sang điểm khác.
  Quyết định không có kho phù hợp bị loại trước khi giới hạn số kết quả.
- Khi sửa, payload chỉ thay phần có quyền tác động. Dòng ẩn/được xem vẫn giữ trong
  dữ liệu lưu; gửi lên dòng ngoài quyền hoặc thay đổi dòng chỉ xem bị từ chối.
  Dữ liệu đầy đủ vẫn dùng cho công thức tổng và kiểm tra toàn vẹn nội bộ.

Cấu hình `QDNH.IMPORT_PACKAGE.WAREHOUSE_ID` đã được cập nhật trực tiếp trên Oracle
và commit transaction ngày 16/10/2026: bỏ giới hạn kho chính để sử dụng đầy đủ các
kho được phân quyền. SQL vận hành và bản sao cấu hình trước khi sửa được lưu riêng
ngoài repository, không đóng gói cùng ứng dụng. Backend bản sửa vẫn cần được triển
khai để áp phân quyền bắt buộc.
Không cần đổi cấu trúc bảng hoặc frontend.

Kiểm tra: `gradlew :config-engine-service:build`.
`DocWarehouseScopeOracleIT` chỉ chạy khi đặt `DTNN_SCOPE_ORACLE_URL`,
`DTNN_SCOPE_ORACLE_USER`, `DTNN_SCOPE_ORACLE_PASSWORD`; kiểm tra cấu hình QDNH hiện tại
trong một transaction `READ ONLY`, không sửa dữ liệu/migration.
