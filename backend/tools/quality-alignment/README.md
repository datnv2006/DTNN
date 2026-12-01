# Đồng bộ BBBGHSO và PKNCL với MD QLCL

Đối chiếu hai tài liệu Lương thực và hai tài liệu Muối trong `D:/Java/demo/business/docs/QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong`, cùng Tổng quan. Mã biểu mẫu là BBBGHSO và PKNCL. Các xử lý chuyên biệt chỉ bật khi cấu hình có luật `QUALITY_POLICY`.

`align_quality.py` tìm trường theo mã chứng từ, khóa lưới và khóa trường; không phụ thuộc ID cố định. Mặc định lập kế hoạch bằng giao dịch chỉ đọc. Truyền mật khẩu bằng biến môi trường `DB_PASSWORD`; có thể đổi `DB_USER`, `DB_DSN`. Không ghi mật khẩu vào tệp.

```powershell
python tools/quality-alignment/align_quality.py --output <thu-muc-sao-luu>
python tools/quality-alignment/align_quality.py --apply --output <thu-muc-sao-luu>
```

Lệnh áp dụng sao lưu toàn bộ dòng trước khi sửa, khóa và so sánh để phát hiện chỉnh sửa đồng thời, parse các SQL nguồn thay đổi, đọc lại mọi giá trị sau ghi rồi mới commit. Chỉ sửa cấu hình của hai biểu mẫu; không chạy DDL hoặc cập nhật hồ sơ nghiệp vụ. Chạy lại sau khi áp dụng phải cho kế hoạch 0 thay đổi. Tệp sao lưu lưu cả ID luật mới và ảnh dòng sau cập nhật.

Khôi phục mặc định cũng chỉ kiểm tra. Chỉ có thể khôi phục nếu tất cả dòng vẫn trùng ảnh sau cập nhật; gặp chỉnh sửa khác sẽ dừng và rollback.

```powershell
python tools/quality-alignment/restore_quality.py <tep-apply-backup.json>
python tools/quality-alignment/restore_quality.py <tep-apply-backup.json> --apply
```

Backend bổ sung chính sách quy trình ký, kiểm đủ bốn cấp kho, tổng hợp chỉ tiêu, kiểm chứng thư đã cấp, chọn người ký nội bộ, xuất cột đúng cấu hình và dữ liệu bản in. PKNCL cấp số ngay khi mở bằng ticket HMAC gắn với người dùng, loại phiếu và chiều chứng từ; ticket có hạn 24 giờ, lưu giữ nguyên số đã hiển thị. Khóa ký lấy từ `doc-numbering.reservation-secret`, mặc định dùng `MASTER_PASSWORD` đã có của môi trường. Các instance phải dùng cùng khóa. Mở rồi bỏ biểu mẫu có thể bỏ qua một số thứ tự.

Frontend hỗ trợ tổng hợp/kết luận tự động, đánh dấu sửa kết luận thủ công, nút cảm quan, chia nhóm quy chuẩn, dòng trống ban đầu, xác nhận xóa chỉ tiêu khi đổi nguồn, chặn lưu thiếu vị trí, giới hạn nút theo trạng thái và giữ ngày bàn giao cũ khi sửa.

`QualityAssetsQa.java` và `quality-qa.gradle` là công cụ QA: đọc hai DOCX/BPMN từ kho tệp bằng cấu hình mã hóa của ứng dụng, dùng phiên Oracle chỉ đọc để điền tám mẫu thử. Không upload hoặc publish. Thiết lập `QUALITY_QA_OUTPUT`, `QUALITY_QA_SNAPSHOT`, `DB_PASSWORD` trước khi chạy:

```powershell
./gradlew.bat :config-engine-service:qualityAssetsQa -I tools/quality-alignment/quality-qa.gradle
```

Cần triển khai đồng thời FE và config-engine-service để sử dụng các hành vi mới. QA bằng fixture và unit test không thay thế nghiệm thu đăng nhập/ký số trên môi trường triển khai.

## Bổ sung sửa lỗi bàn giao hồ sơ ngày 27/10/2026

Form render khôi phục nút kho từ cấp sâu nhất đã lưu; loại hàng thiếu trên biên bản cũ được suy ra từ tên hàng khi đọc/xuất, không ghi lại hồ sơ đã ký. FE giữ mô tả hợp đồng để tìm ngày/NCC, có dòng gợi ý phụ, giữ lọc nâng cao/trang/sắp xếp khi quay lại, báo lỗi dưới cây và theo bảng, và xem tệp bằng query `key`. Tệp mới lưu `fullKey`; API xem hỗ trợ khóa tương đối của bản cũ.

`repair_handover_options.py` sửa nguồn loại hàng trong Oracle để nhận cả Muối/Gạo/Thóc không dấu và Unicode tổ hợp. Mặc định chỉ lập kế hoạch; mỗi lần phải dùng tên backup mới. Khi áp dụng khóa dòng, kiểm nguồn SQL, đọc lại trước commit; chạy lại phải không còn thay đổi. Mật khẩu chỉ lấy từ `DB_PASSWORD`.

```powershell
python tools/quality-alignment/repair_handover_options.py --output <plan.json>
python tools/quality-alignment/repair_handover_options.py --apply --output <backup.json>
python tools/quality-alignment/repair_handover_options.py --restore <backup.json> --output <restore-plan.json>
python tools/quality-alignment/repair_handover_options.py --restore <backup.json> --apply --output <restore-backup.json>
```

Upload stream dùng payload đọc lại được: tối đa 1 MiB trong RAM, lớn hơn dùng tệp tạm; SDK S3 được reset sau khi đọc hết tệp. Checksum chỉ tính một lượt, kích thước không cộng các lần SDK đọc lại. Cần triển khai lại category-service có thư viện fis-file mới để sửa tải ảnh; các service khác dùng thư viện cũng cần bản build tương ứng.

Biên bản cũ Đã duyệt nhưng thiếu ba chữ ký được cảnh báo; luồng ký cũ bị chặn tiếp tục duyệt để không chốt thiếu bên ký. Giữ nguyên PDF và các chữ ký cũ, hủy/lập lại bằng luồng nghiệp vụ và để đúng người ký từng bên thực hiện. Không chèn chữ ký giả, không xóa CURRENT_FILE_KEY để sinh lại bản đã ký. Nút Bước tiếp theo chỉ điều hướng trong cùng nhánh, không ghi hay tự phê duyệt bước mới.
