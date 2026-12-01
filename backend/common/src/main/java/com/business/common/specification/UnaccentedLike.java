package com.business.common.specification;

import com.business.common.util.VietnameseText;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Dựng điều kiện {@code LIKE} <b>không phân biệt dấu tiếng Việt và hoa/thường</b> cho Criteria API.
 *
 * <p>Sinh ra {@code UPPER(TRANSLATE(cột, '<có dấu>', '<không dấu>')) LIKE '%<từ khoá đã chuẩn
 * hoá>%'}. Vì <b>cả hai vế</b> cùng được chuẩn hoá nên <b>một</b> điều kiện phủ được cả hai chiều:
 * gõ {@code luong thuc} ra {@code Lương thực}, mà gõ {@code Lương thực} cũng vẫn ra. Không cần OR
 * thêm một vế "có dấu".</p>
 *
 * <p><b>Vì sao tách ra đây thay vì chép vào từng Specification:</b> vế cột và vế từ khoá phải dùng
 * <b>đúng cùng một</b> bảng ánh xạ ({@link VietnameseText}). Mỗi màn tự chép một bản là sớm muộn sẽ
 * có bản bị sửa lệch — và triệu chứng là <b>lọc thiếu dòng</b>, không phải ném lỗi: API vẫn trả
 * 200, lưới chỉ ít dòng hơn, nhìn y hệt như dữ liệu không tồn tại.</p>
 *
 * <p><b>Hiệu năng:</b> {@code LIKE '%...%'} có ký tự đại diện ở đầu nên vốn đã quét toàn bảng, kể
 * cả khi không bỏ dấu — {@code TRANSLATE} chỉ thêm chi phí <b>mỗi dòng</b>, không làm mất index nào
 * (vì không có index nào dùng được từ đầu). Chấp nhận được với <b>bảng danh mục</b> cỡ vài nghìn
 * dòng. Áp lên bảng lớn (ví dụ {@code DOC_ATTR}) thì phải thêm cột ảo + index theo hàm,
 * <b>đừng bê nguyên lớp này sang</b>.</p>
 *
 * <p><b>Đánh đổi nghiệp vụ:</b> bỏ dấu thì cũng bỏ luôn phân biệt giữa các dấu — gõ {@code ma} ra
 * cả {@code mà}, {@code mã}, {@code mạ}. Đây là hành vi prototype JS đã chạy từ đầu.</p>
 *
 * @since 23/09/2026
 */
public final class UnaccentedLike {

    /**
     * Ký tự escape mặc định cho mệnh đề {@code LIKE}.
     * Dùng để thoát ký tự đại diện {@code %} và {@code _}.
     */
    public static final char DEFAULT_ESCAPE = '\\';

    private UnaccentedLike() {
        // Lớp tiện ích, không khởi tạo.
    }

    /**
     * Chuẩn hoá <b>vế cột</b>: {@code UPPER(TRANSLATE(cột, ACCENTED, PLAIN))}.
     *
     * @param cb     CriteriaBuilder đang dựng truy vấn
     * @param column đường dẫn tới cột chuỗi cần so khớp
     * @return biểu thức đã bỏ dấu và viết hoa
     */
    public static Expression<String> normalizedColumn(CriteriaBuilder cb, Expression<?> column) {
        return cb.upper(cb.function("TRANSLATE", String.class, column,
                cb.literal(VietnameseText.ACCENTED),
                cb.literal(VietnameseText.PLAIN)));
    }

    /**
     * Thoát (escape) các ký tự đại diện của {@code LIKE} ({@code %}, {@code _}) và chính ký tự escape ({@code \}).
     *
     * @param s chuỗi đã chuẩn hoá
     * @return chuỗi đã escape an toàn
     */
    public static String escapeLike(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        String esc = String.valueOf(DEFAULT_ESCAPE);
        return s.replace(esc, esc + esc)
                .replace("%", esc + "%")
                .replace("_", esc + "_");
    }

    /**
     * Chuẩn hoá <b>vế từ khoá</b> theo đúng cách vế cột được chuẩn hoá, escape ký tự đại diện {@code %} và {@code _}, rồi bọc {@code %...%}.
     *
     * @param raw chuỗi người dùng gõ; đã được gọi sau khi kiểm rỗng
     * @return mẫu dùng cho {@code LIKE}
     */
    public static String pattern(String raw) {
        return "%" + escapeLike(VietnameseText.chuanHoa(raw.trim())) + "%";
    }

    /**
     * Điều kiện {@code LIKE} bỏ dấu trên một cột, tự động escape ký tự đại diện và chỉ định escape char {@value #DEFAULT_ESCAPE}.
     *
     * @param cb     CriteriaBuilder đang dựng truy vấn
     * @param column đường dẫn tới cột chuỗi
     * @param raw    chuỗi người dùng gõ
     * @return predicate {@code LIKE} đã chuẩn hoá hai vế
     */
    public static Predicate like(CriteriaBuilder cb, Expression<?> column, String raw) {
        return cb.like(normalizedColumn(cb, column), pattern(raw), DEFAULT_ESCAPE);
    }

    /** {@code true} khi chuỗi rỗng/null/toàn khoảng trắng — tức là không lọc gì. */
    public static boolean isBlank(String raw) {
        return raw == null || raw.trim().isEmpty();
    }
}
