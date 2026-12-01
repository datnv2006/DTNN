package com.fis.bpm.deploy.service.impl;

import com.fis.bpm.deploy.model.ProcessDefinitionView;
import com.fis.core.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static com.fis.bpm.deploy.service.impl.WorkflowDeployServiceImpl.rejectKeyTakenByAnotherProcess;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Chặn deploy khi khoá quy trình đã thuộc quy trình <b>khác</b>.
 *
 * <p><b>Vì sao cần luật này.</b> Flowable coi "deploy lại cùng {@code KEY_}" là lên phiên bản — đó
 * là tính năng, không phải lỗi. Nhưng cùng một lời gọi ấy cũng là cách một luồng vô tình ghi đè
 * luồng của người khác, và engine không phân biệt được hai ý định vì chúng gửi lên y hệt nhau.
 *
 * <p>Đây không phải rủi ro giả định. Prototype có <b>34 luồng nhưng chỉ 25 khoá phân biệt</b>:
 * {@code lt-dau-thau}, {@code lt-truc-tiep}, {@code vt-dau-thau} tồn tại đồng thời ở nhập, xuất và
 * quản lý chất lượng; riêng nhập với QLCL trùng cả 6 khoá. Prototype sống được nhờ biến {@code scope}
 * ngoài khoá, còn {@code ACT_RE_PROCDEF.KEY_} thì duy nhất toàn cục.
 *
 * <p>{@code originalKey} là thứ duy nhất phân biệt được: rỗng = tạo mới, bằng {@code key} = sửa.
 * 5 test dưới đây phủ đủ 5 nhánh của bảng quyết định.
 *
 * <p><b>Không dùng mock framework.</b> Mockito inline cần JVM tự attach agent — trên máy DEV đã
 * gặp {@code MockitoInitializationException: your JDK does not supply a working agent attachment
 * mechanism}. Luật ở đây là logic thuần nên chỉ cần một {@link Supplier}; test chạy được ở mọi môi
 * trường, không cần engine cũng không cần CSDL.
 *
 * @author system
 * @since 2026-08-25
 */
class WorkflowDeployKeyGuardTest {

    /** Khoá đang có chủ. */
    private static Supplier<ProcessDefinitionView> takenBy(String name, int version) {
        return () -> ProcessDefinitionView.builder().key("bất kỳ").name(name).version(version).build();
    }

    /** Khoá còn trống. */
    private static Supplier<ProcessDefinitionView> free() {
        return () -> null;
    }

    @Test
    @DisplayName("Tạo mới + khoá đã thuộc quy trình khác -> chặn, nêu rõ chủ hiện tại và hậu quả")
    void createWithTakenKeyIsRejected() {
        var owner = takenBy("Nhập lương thực, muối - Đấu thầu", 3);
        assertThatThrownBy(() -> rejectKeyTakenByAnotherProcess("lt-dau-thau", null, owner))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("lt-dau-thau")
                .hasMessageContaining("Nhập lương thực, muối - Đấu thầu")
                // Phải nói rõ HẬU QUẢ, không chỉ "trùng khoá": người dùng cần hiểu vì sao bị
                // chặn, nếu không họ sẽ đặt đại 'lt-dau-thau-2' — tệ hơn 'xuat.lt-dau-thau'.
                .hasMessageContaining("ghi đè");
    }

    @Test
    @DisplayName("Tạo mới + khoá đã có chủ nhưng chưa đặt tên -> thông báo lùi về chính khoá đó")
    void rejectionFallsBackToKeyWhenOwnerHasNoName() {
        var owner = takenBy("  ", 1);
        assertThatThrownBy(() -> rejectKeyTakenByAnotherProcess("lt-khac", null, owner))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("'lt-khac'");
    }

    @Test
    @DisplayName("Đổi khoá sang khoá của quy trình khác -> chặn")
    void renameOntoAnotherProcessIsRejected() {
        var owner = takenBy("Nhập lương thực, muối - Đấu thầu", 3);
        assertThatThrownBy(() -> rejectKeyTakenByAnotherProcess("lt-dau-thau", "xuat.lt-thanh-ly", owner))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("lt-dau-thau");
    }

    @Test
    @DisplayName("Sửa đúng quy trình của mình -> cho qua, và KHÔNG truy vấn CSDL")
    void editingOwnProcessSkipsTheLookupEntirely() {
        AtomicInteger lookups = new AtomicInteger();
        Supplier<ProcessDefinitionView> counted = () -> {
            lookups.incrementAndGet();
            // Cố tình trả về "đã có chủ" — chính là bản thân nó. Guard phải thoát TRƯỚC khi
            // hỏi tới, nếu không sẽ khoá luôn việc phát hành phiên bản 2 của mọi quy trình.
            return ProcessDefinitionView.builder().name("Nhập LT - Đấu thầu").version(3).build();
        };

        assertThatCode(() -> rejectKeyTakenByAnotherProcess("nhap.lt-dau-thau", "nhap.lt-dau-thau", counted))
                .doesNotThrowAnyException();

        assertThatCode(() -> {
            if (lookups.get() != 0) {
                throw new AssertionError("Nhánh sửa không được truy vấn CSDL, đã gọi " + lookups.get() + " lần");
            }
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Tạo mới + khoá còn trống -> cho qua")
    void createWithFreeKeyIsAllowed() {
        assertThatCode(() -> rejectKeyTakenByAnotherProcess("nhap.lt-dau-thau", null, free()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Đổi sang khoá còn trống -> cho qua (tạo quy trình mới)")
    void renameOntoFreeKeyIsAllowed() {
        assertThatCode(() -> rejectKeyTakenByAnotherProcess("xuat.lt-dau-thau", "nhap.lt-dau-thau", free()))
                .doesNotThrowAnyException();
    }
}
