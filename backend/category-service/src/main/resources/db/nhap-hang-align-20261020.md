# Đối chiếu và sửa cấu hình nhập hàng — 20/10/2026

**Cập nhật tiếp theo:** đã xóa hoàn toàn `DocWarehouseScope` và reader; thay bằng các luật cấu hình đọc/ghi, thuộc nguồn và thao tác. Xem [báo cáo gỡ chính sách cố định](document-dynamic-policies-20261020.md). Các nhận định giữ lớp này và số liệu bên dưới là lịch sử của lượt trước.


**Cập nhật mới nhất:** đã rà lại theo yêu cầu ưu tiên cấu hình động, gỡ phần lọc nguồn SQL theo bảng viết trong Java và thay hai transform kho bằng nguồn Từ điển trường. Xem [báo cáo rà soát động](nhap-hang-dynamic-review-20261020.md) để biết cấu hình cuối, màn chỉnh sửa, kiểm chứng mới và cách hoàn tác bổ sung. Các số liệu bên dưới ghi lại lượt sửa ban đầu.

Chuẩn đối chiếu: toàn bộ **11 file Markdown** trong `D:\Java\demo\business\docs\nhap-hang\nhap-hang`, cùng yêu cầu đổi nhãn bảng phân bổ thành **Tên hàng / Tổng số lượng nhập**.

## Kết quả đã áp dụng

Đã cập nhật trực tiếp cấu hình Oracle, tác động **206 bản ghi cấu hình khác nhau** qua các lượt sửa và kiểm chứng. Có bản sao trước/sau và dữ liệu hoàn tác. Hai view đọc mới được tạo; không cập nhật chứng từ, số dư hay sổ kho.

| Nhóm | Kết quả |
|---|---|
| QDNH | Giữ đúng nhãn Tên hàng / Tổng số lượng nhập; cha quyết định tùy chọn; thêm thông tin bổ sung, tệp, thời hạn, thời gian thầu và lý do nhập |
| Hàng hóa | LNK/BKCH/PNK ưu tiên lệnh → hợp đồng → quyết định; lấy được hàng khi không có hợp đồng; nhãn hợp đồng gồm tỷ lệ tấm, mùa vụ, năm, xuất xứ |
| Vị trí kho | Cây theo quyết định và quyền kho; cấp cuối BUILDING hoặc LOT theo từng biểu mẫu; API giữ parentId/selectable, backend chặn lưu nút điều hướng |
| BKCH | Đúng bốn trường tổng hợp cân giám định; gợi ý tổng vỏ = số bao × trọng lượng vỏ, cho sửa tay; buộc chọn phương pháp cân |
| PNK | Biên bản lấy mẫu bắt buộc riêng vật tư; số thực nhập mặc định từ số chứng từ, giữ số người dùng đã sửa |
| BBGN | Chọn hàng theo nguồn; ĐVT theo hàng; thành tiền dòng cho nhập; người đại diện lọc theo điểm kho từng bên; tổng hợp ĐVT/đơn giá có nguồn |
| Kiểm kê | Ẩn thông tin tổ trên form; khóa số sổ sách/ĐVT báo cáo; bỏ bắt buộc đề xuất xử lý |
| BBDC/BBXNKL | Bổ sung nguồn đại diện/giấy giới thiệu theo hợp đồng; đúng hai lựa chọn chức vụ; hiện tên hàng |
| Danh sách | Sửa nhãn, bỏ cột tiền trùng; giao diện sử dụng bộ lọc nâng cao theo metadata, ngày dùng khoảng |
| Mẫu lệnh nhập | Hai dòng điểm kho và nhà kho được phân giải riêng; hỗ trợ cả dữ liệu cũ lưu SITE và dữ liệu mới chọn BUILDING |
| Bộ nhớ đệm | Cập nhật DOC_TYPE.UPDATED_AT khi cấu hình con thay đổi để category-service nhận cấu hình mới |

Nguồn quyết định của chứng từ con nhận `PROCESS_INSTANCE_ID?` và lọc loại quyết định. Các trường dùng chung chiều xuất được giữ nhánh nguồn riêng khi sửa quyết định/hàng hóa/đại diện.

## Phần chưa thể chốt khớp hoàn toàn

1. **QDNH.IMPORT_PACKAGE: số lượng theo hợp đồng × điểm kho.** Dữ liệu hiện có không liên kết dòng hợp đồng với phân bổ từng điểm kho. Đã sửa tập địa điểm theo hợp đồng/hàng và quan hệ nạp lại; số lượng vẫn theo nguồn tổng hợp hợp đồng hiện hữu. Nếu một hợp đồng giao cùng hàng cho nhiều điểm, chưa thể coi số lượng từng điểm là đúng. Cần nguồn bảng/API hoặc quy tắc phân bổ có thẩm quyền; không tự chia hay suy diễn từ hai tổng độc lập.
2. **BBKK: tên Tổ trưởng/Thư ký trên bản in.** Đã bỏ nhập tay và ràng buộc trên form; chưa có nguồn xác định đúng người theo Chi cục. Cần bảng/API/mapping Chi cục → Tổ trưởng, chức vụ, Thư ký. Chưa điền tên giả hay chọn tùy ý user của Chi cục.
3. **Triển khai và nghiệm thu:** mã Java/Angular mới ở nhánh `fix/nhap-hang-config-261020` trong hai repo, chưa triển khai lên dịch vụ chạy thực tế. Cần triển khai cùng cấu hình vì backend/FE cũ chưa hiểu đủ tham số cha tùy chọn, metadata cây và phép biến đổi mẫu mới.
4. Chưa xác nhận BPMN đang triển khai, nhánh kết thúc, điều kiện BCKQ sau kết thúc và bố cục toàn bộ mẫu DOCX/PDF. Metadata WF_DRAFT đã công bố không chứng minh quy trình thực tế đúng. Tài khoản business không đọc được bảng runtime Flowable; kết nối BPM bằng cấu hình mặc định không thành công.

Các điểm này còn mở; không coi bản sửa là nghiệm thu 100% phân hệ.

## Kiểm chứng

- **62 test backend đạt**, bao gồm metadata cây, phạm vi kho, cha tùy chọn, không ghi đè snapshot, mặc định số thực nhập, tên điểm kho/nhà kho trên mẫu.
- **52 test frontend đạt**, bao gồm phụ thuộc, form động, giữ giá trị người dùng và bộ lọc danh sách.
- **40 kiểm tra trực tiếp Oracle đạt**, **135 nguồn SQL hiệu lực** phân tích cú pháp thành công. Đã chạy lựa chọn hàng theo lệnh, hợp đồng, quyết định có dòng chứng từ và quyết định chỉ có dữ liệu đồng bộ; kiểm cấp cuối cả chín cây kho.
- Driver JDBC cùng phiên bản backend chạy ba lượt kết nối, mỗi lượt truy vấn LNK/BKCH/PNK: cả **9 truy vấn đạt**, trả dữ liệu; thời gian quan sát 13–263 ms. Không phải cam kết hiệu năng tải lớn.
- Chạy lại kế hoạch sau cập nhật trả **0 thay đổi**. Thử cập nhật/hoàn tác trong transaction khôi phục đúng nội dung bản ghi khi so theo khóa chính.
- `git diff --check` đạt ở cả hai repo.
- Kiểm TypeScript toàn app còn lỗi có sẵn: `app.component.ts` nhập `CdtnnRequestLoadingComponent` nhưng gói `@cdtnn-core/ui` đang cài không export. File này không nằm trong bản sửa; chưa xác nhận full build ứng dụng đạt.

Trong kiểm thử trực tiếp đã tái hiện ORA-03113 với truy vấn lồng fallback trên view UNION/pivot, bằng cả Python và JDBC. Bản cuối chuyển điều kiện ưu tiên dữ liệu chứng từ vào nhánh đồng bộ của view và dùng điều kiện chọn nguồn đơn giản. Không giữ phương án hint hoặc scalar subquery đã thất bại.

## Chạy lại / hoàn tác

Thiết lập `NH_DB_DSN`, `NH_DB_USER`, `NH_DB_PASSWORD` trong môi trường phiên chạy, không ghi mật khẩu vào file hoặc Git. Cần Python có `oracledb`.

```powershell
# Xuất kế hoạch, không ghi DB
python -B align_nhap_hang_20261020.py --output <thu-muc-ke-hoach-moi>

# Áp dụng, chọn thư mục mới để giữ riêng bản hoàn tác
python -B align_nhap_hang_20261020.py --apply --output <thu-muc-backup-moi>

# Kiểm tra chỉ đọc; cần dữ liệu chứng từ mẫu hiện có trong DB
python -B verify_nhap_hang_20261020.py --output <verification.json>

# Hoàn tác một lượt; chặn nếu bản ghi đã được sửa tiếp sau lượt đó
python -B align_nhap_hang_20261020.py --rollback <rollback.json> --output <thu-muc-ket-qua>
```

Nếu hoàn tác toàn bộ lần thực hiện này, chạy các `rollback.json` theo thứ tự ngược: `source-stable-20261020` → `source-optimizer-20261020` → `source-query-20261020` → `followup-20261020` → `applied-20261020`. View đọc mới được giữ lại; cấu hình gốc không tham chiếu chúng. DDL view có implicit commit Oracle nên được thực hiện trước transaction cập nhật cấu hình.

Bằng chứng và bản sao trên máy hiện tại:

`C:\Users\vutha\.codex\visualizations\2026\10\20\01a15824-e2c4-7cf0-a618-db1ce53116f2\nhap-hang-audit`

- `bao-cao-doi-chieu.md`: báo cáo phát hiện ban đầu, giữ nguyên để tra lịch sử.
- `migration-manifest-20261020.json`: các lượt áp dụng, số bản ghi và trạng thái commit.
- `final-config-20261020.json`, `verification-20261020.json`: cấu hình cuối và kiểm tra sau cập nhật.
- Mỗi thư mục áp dụng có `before.json`, `after.json`, `before-views.json`, `plan.json`, `rollback.json`.
