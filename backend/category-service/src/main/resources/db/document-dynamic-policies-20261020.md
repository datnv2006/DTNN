# Gỡ các chính sách chứng từ viết cố định — 20/10/2026

**Rà soát tiếp:** đã gỡ validator hàng viết riêng và nhánh phụ thuộc đặc cách còn sót ở frontend; đồng thời xác định các nhánh liên kết/sinh số/serial còn cần chuẩn hóa cấu hình. Xem [báo cáo phần code trùng cấu hình](dynamic-redundancy-audit-20261020.md). Số kiểm thử bên dưới ghi nhận lượt thay đổi trước.

Đã xóa `DocWarehouseScope`, `DocWarehouseScopeReader` và `DocGridGoodsValidator` khỏi mã nguồn. Bộ máy thực thi còn lại đọc tên trường, nguồn quyền và chính sách thao tác từ cấu hình; không có danh sách mã chứng từ hoặc khóa vị trí nghiệp vụ trong ba bộ thực thi mới.

## Cấu hình ở đâu

| Nội dung | Màn cấu hình / dữ liệu |
|---|---|
| Trường hoặc cột nào phải kiểm quyền đọc/ghi | Cấu hình chứng từ → Luật kiểm tra → `ACCESS_SCOPE` |
| Nguồn SQL xác định phạm vi đọc/ghi và quan hệ cha | Từ điển trường → `ACL_WH_READ`, `ACL_WH_WRITE`, `ACL_WH_PARENT` |
| User được xem/tác động kho nào | Phân quyền kho → `WAREHOUSE_PERMISSION` |
| Giá trị phải thuộc nguồn SQL của trường | Cấu hình chứng từ → Luật kiểm tra → `SOURCE_MEMBER`; nguồn vẫn ở cấu hình trường hoặc Từ điển trường |
| Cho sửa bản từ chối / hủy bản chờ duyệt | Cấu hình chứng từ → Luật kiểm tra → `ACTION_POLICY` |
| Bộ lọc nguồn SELECT và gán cho user/nhóm/toàn hệ thống | Cấu hình quy tắc + Gán quyền dữ liệu; các rule đọc view của lượt trước vẫn hiệu lực |
| Nhãn kho trên mẫu in | Từ điển trường + Cấu hình chứng từ → Mẫu in, dùng `OPTION_LABEL(KEY)` từ lượt trước |

Không thêm bảng hay cột DB. Ba loại luật mới dùng `DOC_FIELD_RULE` hiện có; dropdown, ô tham số và thông báo đã được bổ sung. Backend kiểm cấu trúc JSON và tham chiếu trường trước khi lưu cấu hình.

Ví dụ `ACCESS_SCOPE`:

```json
{"readSource":"ACL_WH_READ","writeSource":"ACL_WH_WRITE","requireAny":["WAREHOUSE_ID"]}
```

`requireAny` buộc có ít nhất một khóa phạm vi để tránh gửi trắng/bỏ khóa. `contextFor` và `contextSource` cho phép cột đơn vị làm thông tin cấp cha của vị trí tác động; quyền của cột con vẫn được kiểm riêng. `APPLY_WHEN` thuộc luật quyền, độc lập với `VISIBLE_WHEN` của trường. Các luật quyền được seed không phụ thuộc việc trường đang ẩn, kể cả cột kho ẩn trên PNK.

Ví dụ `ACTION_POLICY` áp dụng toàn chứng từ, gắn vào trường số chứng từ:

```json
{"editRejected":false,"cancelPending":false}
```

Nếu không có luật, mặc định không sửa bản bị từ chối và cho hủy bản chờ duyệt. Seed giữ chính sách cũ: LNK/BKCH/PNK/BBDC/BBXNKL không hủy khi chờ duyệt; danh sách này chỉ xuất hiện trong dữ liệu khởi tạo, không có trong Java. Muốn thay đổi tiếp thì sửa luật của loại chứng từ tương ứng.

## Cơ chế còn lại trong mã

- `DocConfiguredAccessService`: thực thi luật đọc/ghi chung cho đầu phiếu và từng dòng; giữ nguyên dòng ngoài quyền khi cập nhật; chặn thay đổi, gửi lặp dòng chỉ được xem và xóa cả chứng từ có dòng ngoài quyền.
- `DocSourceMembershipValidator`: kiểm trường bất kỳ có luật `SOURCE_MEMBER`; không nhận SQL từ client và không dựa vào tên `GOODS_ID` hay `DECISION_NO` trong Java. Kiểm trong toàn nguồn, trước giới hạn lựa chọn.
- `DocTypePolicyServiceImpl`: đọc `ACTION_POLICY`, không còn tập mã loại chứng từ cố định.
- `CURRENT_SUBJECT` luôn lấy từ token; client không ghi đè được. Nguồn quyền bị thiếu, sai SQL hoặc tắt sẽ chặn khi thực thi luật đang dùng nguồn đó. Nguồn quyền chạy ngoài bộ lọc SELECT khác để chính luật đã cấu hình là nguồn xác định phạm vi.

Các chốt toàn vẹn như liên kết quyết định cùng Chi cục (`DocDecisionBranchGuard`/`DocBranchScope`), trạng thái quy trình, chữ ký và ghi sổ kho vẫn còn. Đây là các xử lý nghiệp vụ riêng chưa được mô tả đầy đủ bằng các luật cấu hình trên; chưa chuyển hoặc xóa chúng trong lượt này. Không tuyên bố toàn hệ thống đã hết mọi quy ước khóa dữ liệu.

## Seed đã áp dụng

Đã commit 371 thao tác cấu hình: 3 nguồn SQL, 150 luật phạm vi, 39 luật thuộc nguồn, 89 luật thao tác và cập nhật mốc cache cho 90 loại chứng từ. Phạm vi toàn hệ thống vì lớp bị xóa trước đây áp dụng chung, không chỉ 11 biểu mẫu nhập hàng.

Lượt bổ sung commit 40 cập nhật: bỏ điều kiện hiển thị kế thừa ở 24 luật quyền và cập nhật mốc cache của 16 loại chứng từ. Không thêm bản ghi luật trùng. Tổng cuối vẫn là **150 ACCESS_SCOPE, 39 SOURCE_MEMBER, 89 ACTION_POLICY**. Các rule/assignment phân quyền cũ không bị bật lại; không thay đổi quyền user, chứng từ hoặc tồn kho.

Script `seed_document_policies_20261020.py` mặc định chỉ xuất kế hoạch; có `--trial`, `--apply`, `--rollback`. Seed chạy lại không ghi đè chính sách quản trị đã sửa hoặc tắt. Sửa điều kiện hiển thị của lượt đầu chỉ áp cho những luật do chính seed này tạo, chưa được quản trị sửa.

## Kiểm chứng

- **230 kiểm thử backend đạt**: thư viện phân quyền 81, category 82, config-engine 67; có một kiểm thử JDBC Oracle thực sự chạy, không bị bỏ qua.
- **87 kiểm thử frontend đạt** qua hai lượt: 86 hồi quy và một kiểm thử render/chỉnh JSON trong tab luật.
- **42 kiểm tra cấu hình nhập hàng đạt**, 137 nguồn SQL hiệu lực được phân tích cú pháp.
- Đối chiếu SQL quyền với cây/quyền thực tế của **38 tài khoản/ngữ cảnh**, gồm không đăng nhập và subject không tồn tại; đối chiếu quan hệ cha với **165 nút kho**.
- Oracle integration dùng luật DB thật và bộ máy Java: kiểm nguồn đọc, cây, dữ liệu hàng, bỏ assignment; tạo payload hợp lệ và payload có dòng kho ngoài quyền, xác nhận chặn payload ngoài quyền, kể cả trường kho đang ẩn. Chỉ chạy SELECT, không lưu chứng từ kiểm thử.
- Cả hai lượt trial DML/hoàn tác đối chiếu đúng ảnh trước; seed cuối idempotent **0 thay đổi**. Hai repo `git diff --check` sạch.

Mã nguồn ở `fix/nhap-hang-config-261020`, **chưa deploy dịch vụ và frontend**. DB đã seed, cần triển khai bản mã mới để runtime/UI dùng ba loại luật mới. Kiểm thử frontend có chọn phạm vi; full build vẫn có lỗi dependency `CdtnnRequestLoadingComponent` đã ghi ở báo cáo trước. Chưa kiểm thử đầu cuối trên bản ứng dụng đang triển khai.

## Bản sao và hoàn tác

Thư mục bản sao:

`C:\Users\vutha\.codex\visualizations\2026\10\20\01a15824-e2c4-7cf0-a618-db1ce53116f2\document-policy-20261020`

Hai thư mục đã commit là `applied` và `hidden-scope-applied`, đều có `before.json`, `after.json`, `rollback.json`. `verification.json`, `import-verification.json`, `backend-test-summary.json` lưu kết quả kiểm chứng. Các thư mục trial không phải bản hoàn tác của dữ liệu đã commit.

Sau khi thiết lập `NH_DB_DSN`, `NH_DB_USER`, `NH_DB_PASSWORD` qua môi trường, chạy từ thư mục script:

```powershell
python -B verify_document_policies_20261020.py --output <verification.json>
python -B seed_document_policies_20261020.py --output <plan-folder>
```

Hoàn tác cấu hình theo thứ tự `hidden-scope-applied/rollback.json`, rồi `applied/rollback.json`, bằng `seed_document_policies_20261020.py --rollback <backup> --output <result-folder>`. Script chặn nếu bản ghi đã được sửa tiếp. Nếu hoàn tác cùng mã nguồn, cần đưa cơ chế bảo vệ cũ trở lại tương ứng.

Báo cáo này thay thế phần “giữ DocWarehouseScope” của báo cáo rà soát trước. Hai thiếu hụt dữ liệu nguồn đã ghi trước đây (hợp đồng × điểm kho và thành phần tổ kiểm kê theo Chi cục) vẫn cần nguồn nghiệp vụ để hoàn thiện.
