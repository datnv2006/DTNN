package com.business.common.specification;

import com.business.common.entity.ApDomain;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Canh {@link ApDomainSpecification#hasKeyword(String)} — ô "Tìm nhanh" của màn Danh mục dùng chung.
 *
 * <p>Ba thứ được khoá ở đây, cả ba đều <b>vỡ im lặng</b> nếu sai (API vẫn trả 200, bảng chỉ rỗng
 * hoặc thiếu dòng — nhìn y hệt như thật sự không có dữ liệu):</p>
 *
 * <ol>
 *   <li><b>Ghép bằng OR, không phải AND.</b> Mọi spec khác trong lớp ghép bằng AND; ai "dọn code"
 *       cho {@code hasKeyword} về cùng khuôn sẽ biến tìm nhanh thành "phải khớp CẢ 4 cột".</li>
 *   <li><b>Đủ 4 cột</b> {@code TYPE / CODE / NAME / VALUE} — theo tài liệu nghiệp vụ
 *       {@code danh-muc-dung-chung.md} §Vùng tìm kiếm ("quét gộp Loại danh mục · Mã · Tên · Giá
 *       trị") và prototype {@code matchesFilter()}. Thiếu cột nào thì gõ đúng giá trị của cột đó
 *       vẫn ra 0 dòng.</li>
 *   <li><b>Hai vế cùng bỏ dấu.</b> Vế cột qua {@code TRANSLATE}, vế từ khoá qua
 *       {@code VietnameseText}. Bỏ dấu một vế thôi thì gõ có dấu không ra gì mà không báo lỗi.</li>
 * </ol>
 *
 * <p>Test ở mức Criteria API (mock {@code CriteriaBuilder}) chứ không cần DB: cái phải khoá là
 * <b>hình dạng predicate</b>, không phải kết quả truy vấn. Phần "Oracle có chạy được
 * {@code TRANSLATE} hay không" thuộc về {@code ApDomainSpecificationAccentIT}.</p>
 *
 * @since 26/08/2026
 */
class ApDomainSpecificationKeywordTest {

    /** Đúng thứ tự cột hiển thị trên lưới. */
    private static final String[] EXPECTED_COLUMNS = { "type", "code", "name", "value" };

    /**
     * Dựng mock cho chuỗi {@code root.get(cột) -> TRANSLATE(...) -> upper(...) -> like(..., mẫu)}
     * và trả về predicate {@code like} của từng cột theo đúng thứ tự {@link #EXPECTED_COLUMNS}.
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Predicate[] stubChuoiGoi(Root<ApDomain> root, CriteriaBuilder cb, String mauMongDoi) {
        Predicate[] likes = new Predicate[EXPECTED_COLUMNS.length];
        for (int i = 0; i < EXPECTED_COLUMNS.length; i++) {
            Path column = mock(Path.class);
            doReturn(column).when(root).get(EXPECTED_COLUMNS[i]);

            Expression<String> translated = mock(Expression.class);
            doReturn(translated).when(cb)
                    .function(eq("TRANSLATE"), eq(String.class), eq(column), any(), any());

            Expression<String> upper = mock(Expression.class);
            doReturn(upper).when(cb).upper(translated);

            likes[i] = mock(Predicate.class);
            doReturn(likes[i]).when(cb).like(upper, mauMongDoi, UnaccentedLike.DEFAULT_ESCAPE);
        }
        return likes;
    }

    @Test
    @DisplayName("hasKeyword quét đủ 4 cột type/code/name/value và ghép bằng OR")
    @SuppressWarnings("unchecked")
    void hasKeyword_quetDu4Cot_ghepBangOr() {
        Root<ApDomain> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        // Chữ thường + khoảng trắng 2 đầu: phải trim và chuẩn hoá trước khi dựng mẫu.
        Predicate[] likes = stubChuoiGoi(root, cb, "%GDS%");
        Predicate orPredicate = mock(Predicate.class);
        doReturn(orPredicate).when(cb).or(any(Predicate[].class));

        Predicate result = ApDomainSpecification.hasKeyword("  gds  ").toPredicate(root, null, cb);

        assertThat(result).as("phải trả về đúng predicate OR").isSameAs(orPredicate);

        ArgumentCaptor<Predicate[]> captor = ArgumentCaptor.forClass(Predicate[].class);
        verify(cb).or(captor.capture());
        assertThat(captor.getValue())
                .as("phải OR đúng 4 vế, mỗi vế là like() của 1 cột")
                .containsExactly(likes);

        // Chạm đúng 4 cột đó, không sót cột nào.
        for (String column : EXPECTED_COLUMNS) {
            verify(root).get(column);
        }
        verify(cb, never()).and(any(Predicate.class), any(Predicate.class));
    }

    @Test
    @DisplayName("hasKeyword bỏ dấu CẢ HAI vế: cột qua TRANSLATE, từ khoá qua VietnameseText")
    @SuppressWarnings("unchecked")
    void hasKeyword_boDauCaHaiVe() {
        Root<ApDomain> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        // "Lương Thực" -> bỏ dấu -> "Luong Thuc" -> hoa -> "LUONG THUC".
        Predicate[] likes = stubChuoiGoi(root, cb, "%LUONG THUC%");
        doReturn(mock(Predicate.class)).when(cb).or(any(Predicate[].class));

        ApDomainSpecification.hasKeyword("Lương Thực").toPredicate(root, null, cb);

        // Nếu vế từ khoá không bỏ dấu, mẫu sẽ là "%LƯƠNG THỰC%" và không stub nào khớp -> null.
        for (Predicate like : likes) {
            assertThat(like).as("mỗi cột phải sinh 1 predicate like với mẫu đã bỏ dấu").isNotNull();
        }
        // Vế cột phải đi qua TRANSLATE, không được là upper(cột) trần.
        verify(cb, never()).upper(any(Path.class));
    }

    @Test
    @DisplayName("gõ CÓ dấu và gõ KHÔNG dấu cho ra cùng một mẫu LIKE")
    @SuppressWarnings("unchecked")
    void hasKeyword_coDauVaKhongDau_cungMotMau() {
        String[] cachGo = { "Lương Thực", "luong thuc", "LƯƠNG THỰC", "Luong Thuc" };
        for (String keyword : cachGo) {
            Root<ApDomain> root = mock(Root.class);
            CriteriaBuilder cb = mock(CriteriaBuilder.class);
            Predicate[] likes = stubChuoiGoi(root, cb, "%LUONG THUC%");
            doReturn(mock(Predicate.class)).when(cb).or(any(Predicate[].class));

            ApDomainSpecification.hasKeyword(keyword).toPredicate(root, null, cb);

            assertThat(likes[0]).as("cách gõ '%s' phải ra cùng mẫu %%LUONG THUC%%", keyword).isNotNull();
            // 4 cột -> 4 lần like(), tất cả cùng một mẫu đã chuẩn hoá.
            verify(cb, times(EXPECTED_COLUMNS.length)).like(any(Expression.class), eq("%LUONG THUC%"), eq(UnaccentedLike.DEFAULT_ESCAPE));
        }
    }

    @Test
    @DisplayName("gõ ký tự đại diện % hoặc _ hoặc \\ phải được escape an toàn")
    @SuppressWarnings("unchecked")
    void hasKeyword_escapeWildcards() {
        Root<ApDomain> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        stubChuoiGoi(root, cb, "%\\%%");
        doReturn(mock(Predicate.class)).when(cb).or(any(Predicate[].class));

        ApDomainSpecification.hasKeyword("%").toPredicate(root, null, cb);
        verify(cb, times(EXPECTED_COLUMNS.length)).like(any(Expression.class), eq("%\\%%"), eq(UnaccentedLike.DEFAULT_ESCAPE));

        // Test cho _
        Root<ApDomain> root2 = mock(Root.class);
        CriteriaBuilder cb2 = mock(CriteriaBuilder.class);
        stubChuoiGoi(root2, cb2, "%\\_%");
        doReturn(mock(Predicate.class)).when(cb2).or(any(Predicate[].class));

        ApDomainSpecification.hasKeyword("_").toPredicate(root2, null, cb2);
        verify(cb2, times(EXPECTED_COLUMNS.length)).like(any(Expression.class), eq("%\\_%"), eq(UnaccentedLike.DEFAULT_ESCAPE));
    }

    @Test
    @DisplayName("hasKeyword không được bỏ sót cột Loại danh mục và Giá trị")
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void hasKeyword_khongBoSotTypeVaValue() {
        Root<ApDomain> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        doReturn(mock(Path.class)).when(root).get(any(String.class));
        doReturn(mock(Expression.class)).when(cb).function(any(), any(), any(), any(), any());
        doReturn(mock(Expression.class)).when(cb).upper(any(Expression.class));
        doReturn(mock(Predicate.class)).when(cb).like(any(Expression.class), any(String.class), eq(UnaccentedLike.DEFAULT_ESCAPE));
        doReturn(mock(Predicate.class)).when(cb).or(any(Predicate[].class));

        ApDomainSpecification.hasKeyword("x").toPredicate(root, null, cb);

        // 2 cột này là phần Rule §11.6 KHÔNG có; canh riêng để không ai lặng lẽ cắt về 2 cột.
        verify(root).get("type");
        verify(root).get("value");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "   " })
    @DisplayName("keyword rỗng/null/toàn dấu cách -> conjunction, không lọc gì")
    @SuppressWarnings("unchecked")
    void hasKeyword_rong_thiKhongLoc(String keyword) {
        Root<ApDomain> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate alwaysTrue = mock(Predicate.class);
        doReturn(alwaysTrue).when(cb).conjunction();

        Predicate result = ApDomainSpecification.hasKeyword(keyword).toPredicate(root, null, cb);

        assertThat(result).isSameAs(alwaysTrue);
        // Không được chạm vào cột nào -> không sinh điều kiện lọc ngầm.
        verify(root, never()).get(any(String.class));
    }
}
