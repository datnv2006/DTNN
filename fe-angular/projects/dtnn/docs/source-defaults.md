# Giá trị mặc định từ nguồn theo tài khoản đăng nhập

Cơ chế dùng chung cho trường đầu form của mọi loại chứng từ. Không cần thêm cột database.

Trong cấu hình trường:

- Nguồn: SQL hoặc API, trả các lựa chọn `{value, label}`.
- Giá trị mặc định: chọn **Lấy từ nguồn dữ liệu khi thêm mới**, lưu `DEFAULT_EXPR = SOURCE_VALUE()`.
- Chỉ đọc: chọn **Luôn chỉ đọc**, lưu `READONLY_WHEN = ALWAYS`, nếu người dùng không được sửa giá trị này.
- SQL có thể dùng `:CURRENT_USERNAME`: backend bind từ phiên đăng nhập và bỏ qua giá trị client gửi.
- SQL có thể dùng `:FORM_MODE`, khai `DEPENDS_ON = FORM_MODE`, để lấy nguồn riêng khi `CREATE`.

Nguồn trả đúng một kết quả thì dùng làm mặc định khi tạo mới. Nguồn rỗng hoặc nhiều kết quả không tự chọn một dòng.
Trường văn bản, ngày và trường chọn đều dùng được. API dùng điểm kết nối LOOKUP đã cấu hình.

Khi xem/sửa theo ID hoặc số chứng từ, giá trị trên form lấy từ detail và không tự điền lại theo tài khoản hiện tại,
kể cả giá trị đã lưu đang rỗng. Với trường luôn chỉ đọc, backend bỏ giá trị client gửi khi sửa để giữ dữ liệu cũ;
khi tạo mới backend tính lại từ nguồn. Với trường cho phép nhập, giá trị người dùng nhập được ưu tiên hơn mặc định.

Ví dụ seed cho Cấp thực hiện nằm ở `database/seed-261014-doc-field-login-create-default.sql` của workspace.
Mapping tên đơn vị sang cấp được khai trong SQL của seed; engine không chứa tên cấp hay mã chứng từ này.
