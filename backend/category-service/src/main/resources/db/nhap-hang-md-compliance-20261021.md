# Cập nhật nhập hàng theo MD — 21/10/2026

Bản này sửa chế độ chỉ xem của QDNH, bộ lọc trạng thái thực hiện, combobox năm, sửa nội dung BCKQ trong popup, bước BCKQ sau Kết thúc và hai vùng ký Người lập/Thủ kho của PNK. Đây chưa phải xác nhận nghiệm thu toàn bộ 11 MD.

## Cấu hình và thứ tự triển khai

1. Triển khai đồng thời mã category-service, config-engine-service và frontend của thay đổi này. Bản engine cũ không hiểu các khóa ACTION_POLICY mới.
2. Upload `../doc-templates/PNK-md-261021.docx` qua API file của ứng dụng. SHA-256 của tệp: `ac69246864c923492d20becf097b4c32c16b4061a586d7d9bb5eefd35caa21e0`. Lấy **fullKey** trả về; không dùng đường dẫn máy phát triển làm key.
3. Lưu bản trước của DOC_TYPE, DOC_FIELD_RULE, DOC_FIELD_KEY, DOC_TYPE_LIST_COL và các mapping PNK liên quan. Chạy `nhap-hang-md-compliance-20261021.sql` trong một transaction với bind `PNK_TEMPLATE_PATH` là fullKey ở bước 2. Kiểm kết quả rồi commit; gọi `PUT /category/api/doc-type/refresh-cache`.
4. Trong Thiết kế quy trình, đối chiếu bản đang lưu với bản engine mới nhất trước khi áp các tệp `nhap-hang-md-20261021/workflows/*.bpmn`. Các tệp giữ nguyên định nghĩa đang chạy tại lúc kiểm tra, chỉ thêm `appliesWhen=BRANCH_FINISHED=true` cho `sp_BCKQ`. Nếu quy trình đã sửa tiếp, ghép riêng thuộc tính này. Lưu và Đồng bộ qua `/wf-draft/update` và `/wf-draft/deploy` để trạng thái bản thiết kế khớp engine. Không tự đồng bộ các tệp này khi khởi động service.
5. Chạy `nhap-hang-goods-label-source-20261021.sql` trong transaction có bản sao trước: thay 4 nguồn mô tả tên/mã hàng của LNK/BKCH/PNK. Nguồn tên lấy lại tên lưu trên chứng từ hoặc mô tả hợp đồng (giữ tỷ lệ tấm, mùa vụ, năm sản xuất, xuất xứ), rơi về danh mục theo GOODS_ID. Nguồn GOODS_ID và SOURCE_MEMBER vẫn kiểm tra hàng thuộc căn cứ/địa điểm đã chọn. Cách này tránh truy vấn tổng hợp chuỗi trên view UNION/pivot/hierarchy từng làm Oracle đóng phiên. Không dùng nhãn hàng như cơ chế kiểm quyền hoặc kiểm hàng thuộc hợp đồng.
6. Sau khi kiểm truy vấn có phân quyền thành công, bật assignment GLOBAL `NH_READ_V_NH_GOODS_SOURCE` qua màn Gán quyền dữ liệu/API (DEV: ID 84, rule 104). Bật qua API để cache phân quyền được vô hiệu hóa đúng. Assignment này vốn đang tắt khi bắt đầu đối chiếu; không bật trước khi xử lý nguồn mô tả nói trên.

ACTION_POLICY được quản trị tại Hệ thống → Cấu hình chứng từ → Luật kiểm tra, gắn vào DOC_NO:

```json
{"editRejected":false,"cancelPending":false,"readOnlyRecord":true}
```

QDNH đọc cờ `readOnlyRecord` ở cả API và giao diện. Bắt đầu/Kết thúc nhánh vẫn là thao tác tiến độ. Việc soạn thảo/phê duyệt quyết định thuộc Quản lý văn bản.

```json
{"editRejected":false,"cancelPending":false,"previewFields":["REPORT_CONTENT"]}
```

BCKQ chỉ cho sửa các trường CONTENT có trong `previewFields`. Lưu kiểm quyền ghi, khóa dòng và revision; HTML được lọc và validation trước khi commit. Revision là chuỗi SHA-256 của nội dung và trạng thái, không dùng thời gian gửi từ trình duyệt làm khóa phiên bản: Oracle DATE và định dạng thời gian API chỉ giữ đến giây, nên hai lần sửa trong một giây vẫn phải phát hiện nội dung đã đổi. Bản Chờ duyệt chưa có chữ ký được sinh lại PDF, giữ trạng thái. Bản đã duyệt/đã hủy và bản Chờ duyệt có chữ ký hiện bị khóa sửa nội dung. Cần chốt quy tắc thu hồi/trình lại trước khi hỗ trợ sửa bản có chữ ký; không tự xóa chữ ký. Mapping REPORT_CONTENT phải dùng TRANSFORM=HTML và placeholder nằm trong một đoạn riêng để giữ bảng/danh sách.

EXECUTION_STATUS là giá trị tính từ cây khi đọc, không phải cột thật trên DOC_HEADER. Lọc được áp trước phân trang và xuất danh sách, chỉ trên tập ứng viên đã giới hạn quyền và các điều kiện khác. Mỗi IN tối đa 900 ID. Cách tính này đọc toàn bộ tập ứng viên khi có bộ lọc trạng thái; cần đánh giá hiệu năng với tập dữ liệu lớn.

## Kiểm chứng

- Toàn bộ test config-engine: 399 ca, 0 lỗi, 1 ca Oracle opt-in được bỏ qua; category: 472 ca, 0 lỗi.
- 47 test frontend liên quan danh sách/popup/cây đạt; production build đạt.
- SQL chạy thử trong transaction rồi rollback, so sánh bản trước/sau rollback khớp.
- PDF PNK từ API có Người lập/Thủ kho; PDF BCKQ giữ chữ đậm, danh sách số và bảng trong nội dung thử. Đây không phải nghiệm thu mọi dữ liệu dài và mọi vòng ký.
- API BCKQ lưu nội dung trên một bản nháp thử riêng, đọc lại, chặn bản sửa dùng revision cũ, sinh PDF có nội dung vừa lưu; bản nháp thử đã được dọn. Không sửa chứng từ nghiệp vụ có sẵn trong phép thử này.
- 36 lượt SELECT nguồn có thử phân quyền với các nhánh QĐ/lệnh/hợp đồng đạt sau khi đổi nguồn mô tả; một số ca trả rỗng/giá trị null theo dữ liệu thử, không suy ra đủ dữ liệu nghiệp vụ cho mọi nhánh. Test Oracle READ ONLY riêng đã chạy đạt sau khi khôi phục assignment, gồm cây kho, nguồn hàng và payload kho ngoài quyền bị chặn.

## Phần chưa đủ cơ sở kết luận khớp MD

- Chưa có cầu nối nguồn văn bản nhập đã duyệt VB_QD/VB_CV → QDNH và PDF gốc để xử lý ca 1234. Dữ liệu lúc kiểm tra có một VB_QD nhập Dự thảo, chưa có bản Đã duyệt; không lấy trạng thái nội bộ của QDNH để suy trạng thái văn bản nguồn.
- Nguồn hợp đồng × hàng × điểm kho và tổ kiểm kê được chỉ định theo Chi cục chưa có trong các bảng đang truy cập. Không dùng tổng hợp đồng thay phân bổ kho, không tự chọn nhân sự.
- Nhánh cây kiểm kê phải chỉ có một báo cáo KCL/DXXL theo kết quả và dừng tại KCL; cần hoàn thiện dữ liệu/ngữ cảnh điều hướng này. Các node hiện tại chưa đủ điều kiện cấu hình cho nhánh đó.
- MD BBGN mâu thuẫn phạm vi Thời hạn NH; quy tắc BCKQ “chưa Đã duyệt” cần thống nhất với bản Đã hủy và bản Chờ duyệt đã có chữ ký.
- Chưa nghiệm thu đầy đủ vòng tạo/trình/duyệt/hủy/ghi sổ với tài khoản giới hạn kho. Xuất Excel đã bám cột cấu hình mặc định của từng màn, lấy cả ATTR và trạng thái tính theo cây; bộ 7 cột cũ chỉ còn dùng khi chưa có cấu hình cột.

Không sửa chứng từ lịch sử hoặc tồn kho bằng seed này. Hoàn tác cần phục hồi đúng các dòng cấu hình đã sao lưu, mẫu PNK cũ và bản BPMN cũ; kiểm thay đổi tiếp của quản trị trước khi ghi đè. Không hoàn tác engine cũ khi DB còn các khóa policy mới.
