# Backend M01.BBKT — Biên bản thành lập đoàn kiểm tra (Lương thực, muối)

Nguồn đối chiếu: đặc tả `map-db-prototype/docs/QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/LUONG_THUC_MUOI/06-bien-ban-thanh-lap-doan-kiem-tra.md`,
badge map-DB trên form M01.BBKT và `database/schema-oracle.sql`.

> **Lịch sử:** 2026-09-20 hợp nhất hai bản backend cùng viết cho màn này. Giữ bộ `InspectionTeam*`
> (nhiều nghiệp vụ hơn: cụm Định kỳ/Đột xuất, cột Người kiểm tra, 8 ô lọc, 17 test), bê sang bản in
> M01.BBKT cùng 2 endpoint tra cứu của bộ `InspectionTeamMinutes*` rồi xóa bộ đó. Mã chứng từ lấy
> theo migration đã có là `BBKTCL`.

## Dữ liệu

Chạy `database/migrate-bb-thanh-lap-doan-kiem-tra-260920.sql` trước khi dùng API. Script khai
`DOC_TYPE_CODE=BBKTCL`, biểu mẫu `M01.BBKT`, quy tắc số `{MaChungTu}-{So}-{Nam}-{ChiCuc}-{Phong}`,
và sửa khóa chính `DOC_GOODS`/`DOC_WAREHOUSE` thành khóa kép `(DOC_HEADER_ID, SEQ_NO)`.

| Khối | Bảng | Ghi chú |
|---|---|---|
| Header | `DOC_HEADER` | `DIRECTION=IMPORT`, `DOC_TYPE_CODE=BBKTCL`, `RECORD_FORM_NO=M01.BBKT` |
| Số QĐ thành lập đoàn | `DOC_HEADER.DECISION_NO` | bản sao số hiệu; liên kết thật ở `DOC_CROSS_REF` |
| Số kế hoạch · Số lệnh · Số hợp đồng | `PLAN_NO` · `ORDER_NO` · `CONTRACT_NO` | |
| Đoàn kiểm tra | `DOC_HEADER.ORG_UNIT` | badge prototype ghi `DOC_PARTY.ORG_UNIT`, nhưng đây là **một** giá trị của cả biên bản nên để ở header |
| Địa điểm kiểm tra | `DOC_HEADER.ISSUE_PLACE` | bảng không có cột địa điểm kiểm tra riêng |
| Khối lượng · Từ ngày · Đến ngày | `TOTAL_QTY` · `START_DATE` · `END_DATE` | |
| Loại kiểm tra + cụm Định kỳ | `INSPECTION_KIND` · `INSPECTION_CYCLE` · `INSPECTION_PERIOD_NO` · `INSPECTION_YEAR` · `INSPECTION_FROM_DATE` · `INSPECTION_TO_DATE` | service suy From/To theo chu kỳ |
| Loại hàng · Tên hàng | `DOC_GOODS` | tên hàng đầy đủ tra từ `GOODS_ID` khi đọc |
| Kho | `DOC_WAREHOUSE.WAREHOUSE_ID` | Điểm kho và Chi cục suy ngược theo `WAREHOUSE.PARENT_ID` |
| Ngăn kho · Lô | `DOC_BM_WH_INSPECTION.WAREHOUSE_CELL` · `WAREHOUSE_LOT` | nhiều giá trị, nối bằng dấu phẩy |
| Số/Ngày Thông tư căn cứ | `DOC_BM_WH_INSPECTION.CIRCULAR_NO` · `CIRCULAR_DATE` | |
| Mục I · III · IV | `DOC_BM_WH_INSPECTION.INSPECT_RESULT` · `REQUIREMENT` · `INSPECTED_OPINION` | |
| Mục II (Nhận xét, kết luận) | `DOC_HEADER.CONCLUSION` | CLOB, đủ chỗ cho văn bản dài |
| Thành phần đoàn · Đại diện đơn vị | `DOC_PARTY` | `OWNER_TABLE=DOC_HEADER`; `PARTY_TYPE` = `TEAM_LEAD` / `TEAM_MEMBER` / `INSPECTED_REP` |
| Chữ ký | `DOC_SIGNATURE` | đúng **một** dòng, `SIGN_ROLE=TEAM_LEAD` |
| Lịch sử duyệt | `DOC_STATUS_LOG` | |
| Xóa | `DOC_HEADER.STATUS = 0` | xóa mềm, không `DELETE` |

## API — `/api/inspection-team/**` (route gateway `/quality/**`)

| Method | Path | Công dụng |
|---|---|---|
| POST | `/search` | Phân trang, sắp Ngày lập giảm dần. Filter: `keyword` (số biên bản · tên hàng · người kiểm tra), `goodsCategoryId`, `siteId`, `warehouseId`, `approvalStatus`, `decisionNo`, `inspectionKind`, `fromDate`, `toDate` |
| GET | `/{id}` | Chi tiết kèm 2 bảng người, người ký, lý do từ chối |
| POST | `/create` | Tạo Dự thảo, server cấp số |
| PUT | `/update` | Chỉ Dự thảo; bản Từ chối phải Nhân bản |
| DELETE | `/delete/{id}` | Xóa mềm Dự thảo |
| POST | `/delete-batch` | Kiểm hết rồi mới xóa, sai một dòng thì không xóa dòng nào |
| PUT | `/{id}/submit` | Dự thảo / Từ chối → Chờ duyệt |
| PUT | `/{id}/approve` | Chờ duyệt → Đã duyệt, body `{ "pin": "..." }` |
| PUT | `/{id}/reject` | Chờ duyệt → Từ chối, body `{ "reason": "..." }` (lý do không bắt buộc) |
| POST | `/{id}/duplicate` | Nhân bản thành Dự thảo mới |
| POST | `/export` | Xuất Excel theo filter, không phân trang |
| GET | `/{id}/print` | Bản in A4 HTML tự chứa mẫu M01.BBKT |
| GET | `/lookup/decisions?keyword=` | Quyết định nhập đã duyệt |
| GET | `/lookup/goods?goodsCategoryId=` | Tên hàng còn hiệu lực theo loại |
| GET | `/lookup/warehouses?parentId=` | Nút kho con trực tiếp (cascade Điểm kho → Kho → Ngăn → Lô) |

Payload thêm/sửa là `InspectionTeamDto`. Hai lưới dùng `teamMembers` (dòng Trưởng đoàn đặt
`partyType=TEAM_LEAD`, để trống thì coi là `TEAM_MEMBER`) và `inspectedReps`.

## Ba điểm còn treo

1. **Phê duyệt mới là duyệt trạng thái, chưa phải ký số thật.** Repo chưa có dịch vụ xác thực PIN và
   chứng thư. API nhận PIN, kiểm có nhập, rồi ghi `DOC_SIGNATURE` ở chế độ `HASH` kèm băm SHA-256 nội
   dung để đối soát. Khi có nhà cung cấp ký số phải tích hợp xác thực và ghi `SIGNATURE_VALUE` trước
   khi hiển thị nhãn "Đã ký số".
2. **Bảng con `DOC_BM_WH_INSPECTION` đang dùng chung với *BB kiểm tra kho*.** Chú thích bảng trong
   `database-design.md` ghi chỉ tồn tại dòng khi `DOC_TYPE_CODE=WAREHOUSE_INSPECTION`. Sáu cột của nó
   khớp khít M01.BBKT và badge prototype cũng trỏ vào đó; hai loại biên bản không trùng
   `DOC_HEADER_ID` nên dữ liệu không đụng nhau. Cần hanx/BA chốt trước khi lên production.
3. **`PARTY_TYPE` mới.** `TEAM_LEAD` đã có trong chú thích `DOC_SIGNATURE.SIGN_ROLE`, còn
   `TEAM_MEMBER` và `INSPECTED_REP` chưa nằm trong danh sách chú thích của `DOC_PARTY.PARTY_TYPE`.
   BA cần bổ sung vào tài liệu danh mục.
