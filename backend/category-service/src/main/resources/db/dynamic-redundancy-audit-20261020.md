# Rà phần code trùng với cấu hình động — 20/10/2026

Phạm vi: form chứng từ nhập/xuất của config-engine, workspace Angular, màn cấu hình Hệ thống và nguồn cấu hình Oracle hiện tại. Đã đọc nguồn trực tiếp; phiên không có công cụ GitNexus nên không xác nhận bằng chỉ mục đồ thị. Không suy rằng cứ có màn cấu hình là có thể xóa mọi bộ thực thi phía backend.

## Hai phần dư đã gỡ tiếp

1. **`DynamicDocumentWorkspaceComponent.gridGoodsError()`**: tự chặn lưu dựa vào tên `GOODS_ID`, phụ thuộc `DECISION_NO` và cache lựa chọn. Backend đã có luật `SOURCE_MEMBER` trong `DOC_FIELD_RULE`; Java thực thi được cho trường bất kỳ. Oracle xác nhận cả năm cấu hình hàng phụ thuộc quyết định (BKCH, QDNH, LNK, PNK, BBGN) đều có luật này. Validator riêng ở FE vẫn chạy khi quản trị tắt luật, lại buộc cache phải tải xong dù backend kiểm được toàn nguồn. Đã bỏ phương thức và chỗ gọi; lỗi thuộc nguồn được backend trả theo luật đang hiệu lực.
2. **Nhánh đặc cách `GOODS_ID` trong `colParams()`**: tự bỏ phụ thuộc `DECISION_NO` khi có `DOC_NO`. Cấu hình QDNH hiện là `DOC_NO,DECISION_NO?,BRANCH_UNIT_ID?`; `buildDependencyParams` đã diễn giải dấu `?` cho mọi trường. Đã bỏ nhánh riêng để trường bắt buộc/tùy chọn tuân đúng metadata.

Đã thay các kiểm thử của validator FE bị xóa bằng kiểm thử phụ thuộc bắt buộc/tùy chọn, phân biệt cache theo tham số, xóa trường con khi cha đổi và gửi dữ liệu để backend kiểm thuộc nguồn. Kiểm tra toàn nguồn, giá trị giả mạo, trường tên bất kỳ và trường hợp không có luật vẫn có kiểm thử backend từ lượt trước.

## Các phần còn chồng với cấu hình, cần xử lý tiếp có điều kiện

| Vị trí | Phần viết cố định | Cấu hình tương ứng | Điều kiện để bỏ |
|---|---|---|---|
| `DocFieldLinkSync.DEFAULT_LINK_TYPES`, `EXPORT_DECISION_LINK_TYPES`, nhánh dự phòng của `linkTypeOf()` | Tự gán vai `DECISION` cho `DECISION_NO` / `PARENT_DECISION_NO` dù từ điển để trống | Từ điển trường → `DOC_FIELD_KEY.LINK_TYPE` | DB hiện cả hai khóa đều `LINK_TYPE=NULL`. Phải chuẩn hóa khóa/vai theo từng ngữ cảnh nhập/xuất trước; `DECISION_NO` trên quyết định xuất có thể là số của chính văn bản. Không seed vai toàn cục rồi xóa nhánh xuất một cách máy móc. Giữ bộ đồng bộ `DOC_CROSS_REF`, chỉ bỏ phần tự đoán vai sau khi metadata đủ. |
| `DocHeaderServiceImpl.create()` → `DocNoGeneratorImpl`; `DocNumberFormat.FALLBACK_RULE` | Ngoài bộ sinh theo cấu hình còn bộ sinh `BB-<năm>/<NNN>` bằng `DOC_NO_SEQUENCE`; formatter cũng tự chọn mẫu khi quy tắc trống | Danh mục chứng từ → `DOC_TYPE.NUMBERING_RULE`, bộ cấp số chung → `DOC_NO_COUNTER` | Có 126 loại hiệu lực, 120 đã khai quy tắc, 6 còn trống. Bộ sinh BB là phương án khi bộ chung trả null; quy tắc trống hiện đi qua mẫu dự phòng của formatter, không trực tiếp là nguyên nhân gọi bộ BB. Cần thống nhất xử lý thiếu/sai cấu hình và hết lần thử trùng số, chuẩn hóa seed trước khi xóa các phương án dự phòng. Không xóa `DocTypeNumbering` hoặc bộ khóa/tăng counter chung. |
| `DynamicDocumentWorkspaceComponent.serialContext()` / `serialRequest()` | Đọc cứng lưới `GOODS`, các khóa kho theo thứ tự ưu tiên và hàng/SL/số phiếu; chưa dùng ánh xạ tham số của lưới để dựng ngữ cảnh serial | Cấu hình chứng từ → Lưới → Tham số, `DOC_TYPE_GRID_PARAM` | DB hiện nguồn STOCK hiệu lực là XHTT/SERIAL nhưng chưa có tham số cho lưới này; hai tham số đang có thuộc cấu hình thử TEST_BBGN-2-2. Cần seed ánh xạ cho XHTT rồi cho runtime đọc metadata; vẫn giữ việc kiểm serial có thực, đang ở kho và chưa bị phiếu khác giữ. |

Sáu loại thiếu quy tắc sinh số: `CHUNGTHU`, `TEST_PNK`, `FAKE-PNK`, `VB_QD`, `VB_TTR`, `VB_CV`. Không tự đoán cấu trúc số mới trong lượt rà này.

## Cần gộp đường thực thi, chưa phải xóa cả tính năng

`DocGridAttrEnricher` có bộ tách tham số, bind và chạy SQL riêng (`extractParams`, `executeSqlQuery`) trong khi `DocFieldOptionService` đã có bộ nạp SQL, xác thực SQL và tham số hệ thống dùng chung. Nên cho chức năng tự điền lưới dùng bộ nạp chung. Bản thân enrich vẫn cần để điền cột từ metadata khi client chưa gửi; verifier kiểm khớp giá trị là chức năng khác. Hiện có 67 trường lưới SQL readonly hiệu lực, nên không được xóa cả enrich và bỏ mất việc tự điền.

Các bộ như `DocConfiguredAccessService`, `DocSourceMembershipValidator`, `DocAggregateDefaults`, `DocFieldPolicyService`, `DocTypeConfigServiceImpl` là bộ thực thi metadata, không có bằng chứng chúng dư chỉ vì có màn cấu hình. `DocDecisionBranchGuard`, trạng thái thực hiện, ký duyệt và cập nhật tồn kho cũng chưa có cấu hình tương đương đầy đủ để thay toàn bộ; cần đánh giá từng luật thay vì xóa theo tên lớp.

## Trạng thái

- Lượt này chỉ gỡ hai nhánh FE đã có cấu hình thay thế đầy đủ; các mục trong bảng là phát hiện và điều kiện xử lý tiếp, chưa tuyên bố đã xóa.
- Đối chiếu DB bằng transaction chỉ đọc; không sửa seed hoặc dữ liệu Oracle trong lượt này.
- Ảnh kết quả đối chiếu: `C:\Users\vutha\.codex\visualizations\2026\10\20\01a15824-e2c4-7cf0-a618-db1ce53116f2\dynamic-redundancy-audit.json`.
- **72 kiểm thử frontend liên quan đạt**, gồm workspace, phụ thuộc, luật cấu hình và hồi quy nhập hàng; hai repo `git diff --check` sạch. Không thay đổi Java thực thi trong lượt này. Mã nguồn chưa triển khai.
