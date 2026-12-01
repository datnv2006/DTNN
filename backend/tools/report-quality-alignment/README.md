# Căn chỉnh 12 báo cáo chất lượng theo MD

Nguồn yêu cầu: `D:/Java/demo/business/docs/bao-cao/2. Bao-cao-chat-luong`, kèm quy tắc dùng chung trong `Mo_ta_chung_bao_cao.md`. Phạm vi: CLGXK, HHG, GHH, CLTXK, HHT, THH, CLMNK, CLBQM, CLMXK, HHM, VTDHBH, VTHHLK.

## Nội dung

- HHG/HHT/HHM: thêm Quyết định của Cục và Ngày ban hành vào bộ lọc, popup lập, cột danh sách, khóa trùng và bộ lọc báo cáo cấp dưới đã ký; dữ liệu hệ thống phải khớp quyết định. Giữ nguyên tiêu đề bản in hao hụt.
- GHH/THH/VTHHLK: lần lượt 14/12/10 cột, số thứ tự liên tục; thêm thời gian quy định 18/18/60 tháng, để trống trên dòng tổng hợp, xếp tháng/ngày thực tế trước thời điểm kiểm tra. GHH/THH tính tổng cộng ở cuối báo cáo để hiển thị đúng ngay đầu bảng.
- CLBQM: chỉ Tháng/Quý; mặc định kỳ trước, hiển thị bộ chọn quý/năm khi chọn Quý.
- Metadata `reportParamRules:1` điều khiển kiểm bắt buộc khi lập/xuất, giới hạn ngày/số quyết định, nguồn loại trừ nhau, lọc danh sách, ngày mặc định và báo cáo chỉ xem/xuất. Chuỗi `scriptOnChange` cũ vẫn được chấp nhận.
- Backend dùng năm xuất để sinh số báo cáo hao hụt; xem trước không lưu bản hoặc tiêu thụ số. Bản đã lập xuất Excel qua snapshot, giữ số cũ, không kiểm trùng như khi lập mới.
- Kho bị chặn lập trong các báo cáo có chính sách cấp lập tối thiểu SITE; bốn báo cáo hết hạn/đến hạn chỉ xem và xuất.

Các MD GHH/THH có đoạn nguồn ký cũ mâu thuẫn với bảng cấu hình cuối. Áp dụng quy tắc chi tiết chỉ xem/xuất, không luồng duyệt. VTHHLK dùng 60 tháng theo chính giả định được ghi trong MD. Mẫu VTDHBH giữ tiêu đề **ĐẾN HẠN BẢO HÀNH** theo mục bản in của tài liệu. Chữ “Lượng xuất” trên mẫu muối nhập giữ theo MD.

## Công cụ và thứ tự chạy

Mật khẩu lấy từ `DB_PASSWORD`; `DB_USER`, `DB_DSN` tùy chọn. Mặc định kết nối Oracle đã cung cấp trong phiên làm việc. Không ghi mật khẩu vào tệp. Các lệnh dưới đây chạy từ backend.

1. `align_reports.py --output <plan>` chỉ đọc, tạo ảnh trước và kế hoạch. `--trial` thực hiện toàn bộ DML/đọc lại rồi rollback (sequence có thể tăng).
2. `apply_packages.py --backup <backup-moi> --apply` sao lưu các đơn vị package (GRAINS, MATERIALS, STORAGE — mỗi cái gồm spec + body), cập nhật các source thay đổi trong `sources/`, compile và kiểm `USER_ERRORS`. Khi compile thất bại, tự phục hồi source trước đó.
3. `PublishReportAssets.java <backend> <plan>` dùng runtime classpath của report-service; đọc cấu hình S3 đã mã hóa của ứng dụng, tải lên khóa mới chứa SHA-256, GET lại và so byte. Không ghi đè khóa cũ. Manifest lấy từ kế hoạch cuối cùng.
4. `align_reports.py --apply --output <applied>` khóa và so ảnh trước, ghi/đọc kiểm từng dòng, commit sau khi toàn bộ khớp. Giữ `rollback.json` và toàn bộ bản sao package/template ngoài repository.
5. Chạy lại kế hoạch phải trả 0 thay đổi. `verify_live.py --output <verification>` chạy thủ tục trong giao dịch chỉ đọc, kiểm ca hợp lệ và ca lỗi.

`audit-classpath.gradle` có task `:report-service:writeReportAuditClasspath`, nhận đường dẫn đầu ra qua `REPORT_AUDIT_CLASSPATH`. Các source launcher Java có thể chạy qua Java argument file để tránh giới hạn độ dài command line Windows.

`prepare_sources.py --baseline <source-backup>` và `prepare_templates.py --baseline <assets-backup>` sinh các source/template cuối từ bản sao trước sửa. Không dùng thư mục đã sửa làm baseline. Các tệp đã sinh được lưu cùng công cụ; không cần chạy lại khi áp dụng.

## Khôi phục

`align_reports.py --rollback <applied/rollback.json> --output <check>` chỉ kiểm rollback rồi hủy giao dịch. Thêm `--apply` để khôi phục thật. Chỉ chấp nhận bản ghi có trạng thái committed và ảnh sau vẫn trùng, tránh ghi đè thay đổi của người khác. Khóa template cũ được phục hồi cùng REPORT_CONFIG; không cần xóa các object mới. Khôi phục package bằng các source gốc trong bản sao, compile lại cả ba body; Oracle DDL không nằm trong giao dịch DML.

## Kiểm tra và triển khai

- `gradlew.bat --offline :report-service:test`.
- FE: `pnpm exec ng test dtnn --watch=false --browsers=ChromeHeadless --include='**/report-viewer/**/*.spec.ts'`, sau đó production build dtnn.
- `prepare_fixtures.py --output <fixtures>` bỏ truy vấn ở bản sao phục vụ QA. `TemplateLayoutCheck.java <templates> <fixtures> <qa>` compile 12 template thật, điền fixture rồi xuất 14 cặp PDF/XLSX (thêm ba cấp ký của CLGXK). Đây là dữ liệu giả để kiểm bố cục, không phải số liệu nghiệp vụ.

Cần triển khai **FE và report-service cùng phiên bản** để áp dụng các hành vi giao diện/validation/list mới. Cấu hình Oracle, package và template S3 có thể cập nhật độc lập, nhưng các luật JSON mới cần mã ứng dụng trong nhánh này. Chưa thay thế nghiệm thu đăng nhập, phê duyệt và ký số thực tế. Nếu truy vấn thử trả 0 dòng, việc thủ tục chạy thành công chỉ chứng minh đường truy vấn không lỗi; không chứng minh tính đúng của số liệu trên hồ sơ thực.

## Bổ sung VTDKBD – đến kỳ bảo dưỡng

VTDKBD dùng `reportView.viewOnly=true`, Tên hàng có `emptyLabel=-- Tất cả --`, Tháng dùng `defaultExpr=NEXT_MONTH` và bỏ ngày mặc định cố định. Backend tính ngày mặc định tại thời điểm gọi API; FE tính lại khi mở/làm mới. Chặn lập báo cáo trước khi ghi bản hoặc tạo file.

Mẫu trên S3 xử lý null và node gốc 0 cùng là Tất cả; thông báo rỗng luôn có tên hàng; tên Kho kèm ngày nhập lô. Chân Người lập biểu nằm ở cuối nhóm tổng và bật preventOrphanFooter để không tách riêng người lập sang trang trống. Giữ bảy cột và nguồn ngày bảo dưỡng/bảo hành hiện có. Không sửa package Oracle trong đợt bổ sung này.

`MaintenanceLayoutCheck.java <template> <fixture> <output>` compile mẫu thật, xuất tám fixture PDF/XLSX (toàn bộ, nhóm/loại hàng, Điểm kho/Kho, các trường hợp rỗng). Khi có DB_PASSWORD, chạy thêm ba lần xuất qua kết nối Oracle chỉ đọc. SQL/JRXML/Python và bản sao cấu hình được giữ ngoài Git theo yêu cầu; công cụ QA không tự cập nhật DB/S3.

## Quy ước source package (PL/SQL)

- Mỗi package có 2 file trong `sources/`: `<TÊN>-PACKAGE.sql` (spec) và `<TÊN>-PACKAGE_BODY.sql` — hiện có `PCK_RPT_QUALITY_GRAINS`, `PCK_RPT_QUALITY_MATERIALS`, `PCK_RPT_QUALITY_STORAGE`.
- **Mọi dòng ≤ 4000 byte (UTF-8), nên giữ ≤ 3500.** `USER_SOURCE.TEXT` chỉ 4000 byte; dòng dài hơn bị Oracle chẻ đúng 4000 byte, có thể giữa ký tự UTF-8, và bản rút ra bằng `USER_SOURCE`/`DBMS_METADATA.GET_DDL` rồi biên dịch lại sẽ mang U+FFFD (đã gặp ở `PCK_RPT_QUALITY_MATERIALS`: chuỗi `TRANSLATE` bỏ dấu mất chữ `Ị`, cột "Độ ẩm" không khớp). Cắt dòng SQL tĩnh tại khoảng trắng ngoài chuỗi, chuỗi dài thì nối `||` nhiều dòng.
- Áp lên DB **từ file repo** (đọc UTF-8, `CREATE OR REPLACE` + nội dung file), không dùng bản rút từ DB. Sau khi áp kiểm `USER_OBJECTS.STATUS = 'VALID'`, `USER_ERRORS` rỗng và `DBMS_LOB.INSTR(DBMS_METADATA.GET_DDL('PACKAGE_BODY', '<TÊN>'), UNISTR('\FFFD')) = 0`.
