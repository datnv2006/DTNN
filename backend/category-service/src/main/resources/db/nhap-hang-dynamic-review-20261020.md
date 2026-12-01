# Rà soát cấu hình động nhập hàng — 20/10/2026

**Cập nhật tiếp theo:** đã xóa hoàn toàn `DocWarehouseScope` và reader; thay bằng các luật cấu hình đọc/ghi, thuộc nguồn và thao tác. Xem [báo cáo gỡ chính sách cố định](document-dynamic-policies-20261020.md). Các nhận định giữ lớp này và số liệu bên dưới là lịch sử của lượt trước.


Đã đối chiếu menu Hệ thống, giao diện quản trị, bộ máy thực thi và seed trên Oracle. Kết quả: phần lọc nguồn và ánh xạ nhãn có thể đặt trong cấu hình; không cần duy trì switch Java riêng cho từng bảng/view nhập hàng.

## Các màn cấu hình đã có

Menu Hệ thống có **14 màn con**, trong đó **8 màn** liên quan trực tiếp tới cấu hình nhập hàng:

| Màn | Đường dẫn giao diện | Dữ liệu / trách nhiệm |
|---|---|---|
| Phân quyền kho | `/warehouse-permission` | WAREHOUSE_PERMISSION: kho được xem/tác động theo user |
| Cấu hình quy tắc | `/permission-config/rule` | DATA_PERMISSION_RULE: điều kiện lọc bảng/view |
| Gán quyền dữ liệu | `/permission-config/assignment` | DATA_PERMISSION_ASSIGNMENT: rule áp cho ai, trạng thái hiệu lực |
| Cấu hình chứng từ | `/category/doc-type-config` | 9 tab: cấu trúc, trường, lưới, luật, lookup, mẫu, cột danh sách và hành vi |
| Từ điển trường | `/category/doc-field-key` | DOC_FIELD_KEY: kiểu dữ liệu, nguồn SQL/API và nguồn tra nhãn dùng chung |
| Cấu hình API | `/category/endpoint-config` | ITG_ENDPOINT: nguồn gọi hệ thống ngoài |
| Quản lý menu | `/menu-item` | MENU_ITEM, MENU_ITEM_PROCESS: menu, loại hàng, hình thức, quy trình |
| Thiết kế quy trình | `/workflow/process-list` | Định nghĩa quy trình, bước thực hiện |

Sáu màn còn lại: cấu hình ghi nhật ký thay đổi; kết nối CSDL báo cáo; nguồn API báo cáo; nhóm báo cáo; quản lý báo cáo; quản lý người dùng.

## Đã sửa lại theo hướng cấu hình

1. **Gỡ bộ lọc nguồn viết riêng trong `DocWarehouseScope`.** Không còn danh sách SOURCE_TABLES, switch theo tên bảng/view, `restrictSql`, `restrictOptionSql` hoặc bộ lọc API theo tên trường. Nguồn SQL đi qua `DataPermissionStatementInspector` chung, đọc rule/assignment trong DB. API dùng nguồn đã cấu hình; không có bộ lọc riêng của nhập hàng chèn sau response.
2. **Seed ba rule đọc cùng ba gán GLOBAL mới**, thay cho chính sách nguồn từng nằm trong Java:

   | ID rule | ENTITY_NAME | RULE_CODE |
   |---|---|---|
   | 102 | V_NH_WAREHOUSE | NH_READ_V_NH_WAREHOUSE |
   | 103 | V_NH_LOCATION_SOURCE | NH_READ_V_NH_LOCATION_SOURCE |
   | 104 | V_NH_GOODS_SOURCE | NH_READ_V_NH_GOODS_SOURCE |

   Mỗi rule dùng `inPermittedWarehouseTree`; nguồn hàng cho phép dòng hợp đồng chưa có vị trí kho bằng nhánh `isNull`. Các điều kiện sửa được ở **Cấu hình quy tắc**, phạm vi áp dụng sửa ở **Gán quyền dữ liệu**. `V_NH_WAREHOUSE` là view đọc thông thường; không chứa user hoặc chính sách quyền.
3. **Bộ máy chung hỗ trợ chọn rule trên view.** Màn quản trị trước đây chỉ liệt kê USER_TABLES nên không sửa được chính sách cho các nguồn dạng view. Đã bổ sung USER_VIEWS, giữ kiểm kiểu cột như bảng thường. Không liệt kê cố định tên view trong Java.
4. **Toán tử cây là khả năng chung**, có cả trên Query Builder và backend: `inPermittedWarehouseTree` gồm kho được cấp quyền, kho con và nút tổ tiên để dựng cây. Không mở nhánh anh em của tổ tiên. Toán tử `inPermittedWarehouse` cũ giữ nguyên nghĩa.
5. **Bỏ hai phép biến đổi mẫu in riêng cho kho.** Thay bằng `OPTION_LABEL(NH_SITE_TEXT)` và `OPTION_LABEL(NH_BUILD_TEXT)`. Hai nguồn SQL nằm trong **Từ điển trường**; ánh xạ chọn tại **Cấu hình chứng từ → Mẫu in**. Renderer chỉ hiểu cú pháp chung `OPTION_LABEL(KEY)`, truyền `OPTION_VALUE` là giá trị cần tra; không biết SITE, BUILDING hoặc tên bảng WAREHOUSE.
6. **Màn quản trị lưu được phụ thuộc tùy chọn.** Đã sửa validator để nhận `DECISION_NO?`, `PROCESS_INSTANCE_ID?`; không còn tình trạng seed chạy được nhưng mở cấu hình và lưu lại thì bị từ chối vì dấu `?`.
7. **Dọn gán quyền mồ côi.** Hai assignment 19 và 46 đang bật nhưng trỏ tới rule 71 và 74 không tồn tại; đã chuyển STATUS=0. Các rule/gán quyền cũ khác, kể cả những dòng bạn đã tắt, giữ nguyên. Đã đối chiếu toàn bộ ảnh trước/sau theo ID để xác nhận.

Lượt này commit **34 thay đổi cấu hình chứng từ** và **8 thay đổi phân quyền**. Chạy lại cả hai seed đều trả **0 thay đổi**. Seed quyền mới không bật lại các rule hoặc assignment đã được quản trị tắt sau khi tạo.

## Vì sao vẫn giữ một phần DocWarehouseScope?

Lớp này còn bảo vệ **dữ liệu đã lưu và quyền tác động** theo WAREHOUSE_PERMISSION: giữ nguyên dòng người dùng không được sửa, không cho request thay/xóa dòng chỉ có quyền xem, kiểm vị trí và nội dung được phép tác động. Có kiểm tra cả phía đọc response đối với các dòng chứng từ đã lưu.

Đây là đường thực thi quyền dữ liệu của màn **Phân quyền kho**, khác việc khai điều kiện nguồn SELECT. Bộ máy DATA_PERMISSION hiện tại chỉ rewrite SELECT; nó không tự bảo vệ việc client gửi lại toàn bộ lưới để UPDATE/DELETE. Vì vậy bỏ cả lớp này chỉ vì đã có rule đọc sẽ làm mất phần bảo vệ thao tác ghi. Quyền cấp cho user vẫn lấy từ bảng cấu hình, không có user hay kho cụ thể được viết trong Java.

Lớp còn dùng các khóa vị trí chuẩn của mô hình chứng từ và kiểm phạm vi quyết định khi lưu. Không chuyển các chốt toàn vẹn đó thành bộ lọc giao diện. Nếu muốn mọi khóa vị trí tùy ý cũng cấu hình được, cần bổ sung metadata vai trò khóa dữ liệu; các màn hiện tại chưa có thuộc tính này.

## Kiểm chứng và trạng thái triển khai

- **173 test backend đạt**: thư viện phân quyền 81; category-service 38; config-engine-service 54, gồm một kiểm thử Oracle thật.
- **62 test frontend đạt**, gồm Query Builder và tab cấu hình mẫu in.
- **42 kiểm tra DB đạt**, **137 nguồn SQL** hiệu lực và nguồn nhãn mẫu phân tích cú pháp thành công; hai nguồn nhãn được chạy với dữ liệu kho thật.
- Oracle integration test dùng rule được seed thật + compiler chung + JDBC: kiểm đúng tập kho và nút cha, cả 9 cây, nguồn hàng LNK/BKCH/PNK chạy lặp; mô phỏng tắt assignment làm query trở lại nguyên bản. Không dùng bộ viết lại SQL cũ trong DocWarehouseScope, không ghi chứng từ kiểm thử.
- Trial seed quyền đã kiểm cập nhật, idempotence và hoàn tác đúng dữ liệu, kể cả JSON CLOB Oracle 19c và timestamp có phần lẻ.
- Seed đã commit vào DB. Mã nguồn vẫn ở nhánh `fix/nhap-hang-config-261020`, **chưa triển khai lên dịch vụ**. Cần triển khai category-service, config-engine-service/thư viện phân quyền và frontend cùng nhau để màn quản trị thấy view/toán tử/nguồn nhãn mới. Cache danh sách bảng có TTL ngắn; thay đổi sau đó qua màn quản trị sẽ dùng luồng xóa cache hiện có.
- Full build frontend vẫn có lỗi dependency `CdtnnRequestLoadingComponent` được ghi ở báo cáo trước. Không xác nhận giao diện đang deploy đã cập nhật.

## Seed và bản hoàn tác

Sau khi thiết lập NH_DB_DSN, NH_DB_USER, NH_DB_PASSWORD qua môi trường:

```powershell
python -B align_nhap_hang_20261020.py --apply --output <backup-cau-hinh-moi>
python -B seed_nhap_hang_dynamic_scope_20261020.py --apply --output <backup-quyen-moi>
python -B verify_nhap_hang_20261020.py --output <verification.json>
```

Bản sao lượt này nằm trong:

`C:\Users\vutha\.codex\visualizations\2026\10\20\01a15824-e2c4-7cf0-a618-db1ce53116f2\dynamic-review-20261020`

Hai thư mục **đã commit**: `documents-final`, `permissions`, mỗi thư mục có ảnh trước/sau và `rollback.json`. Thư mục `documents` là lần thử thất bại do độ dài TRANSFORM, transaction cấu hình đã rollback, không dùng nó để hoàn tác dữ liệu đã commit.

Hoàn tác lượt này theo thứ tự: `seed_nhap_hang_dynamic_scope_20261020.py --rollback <permissions/rollback.json> --output <ket-qua>` rồi `align_nhap_hang_20261020.py --rollback <documents-final/rollback.json> --output <ket-qua>`. Script chặn nếu bản ghi đã được quản trị sửa tiếp. Các view đọc được giữ lại.

Hai thiếu hụt nguồn nghiệp vụ ở báo cáo trước vẫn còn: phân bổ số lượng hợp đồng × điểm kho và người trong tổ kiểm kê theo Chi cục. Rà soát động không tự tạo ra hai nguồn dữ liệu đó.
