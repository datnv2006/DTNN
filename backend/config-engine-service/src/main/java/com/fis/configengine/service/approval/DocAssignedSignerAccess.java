package com.fis.configengine.service.approval;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Người được giao bước ký đang mở của một chứng từ được XEM + KÝ chứng từ đó dù phạm vi dữ liệu theo kho không phủ —
 * vd BBGN Điều chuyển nội bộ ký 2 điểm kho (bien-ban-giao-nhan.md:51,134,163): bước bên giao giao cho người của điểm
 * kho giao, còn phạm vi dữ liệu ({@code V_NH_DOCUMENT_SCOPE}) chỉ theo vị trí lưu kho bên nhận ⇒ người ký không mở được
 * chứng từ, chuỗi ký kẹt (G2 #10).
 *
 * <p>Chỉ mở cho ĐÚNG người: chứng từ đọc được theo phạm vi thường thì chạy như cũ; không đọc được thì chỉ bỏ phạm vi khi
 * người đang đăng nhập là assignee của task Flowable đang mở của chính chứng từ đó ({@link DocSignPermission}), và chỉ
 * trong lời gọi đó. Hết bước (đã ký / bị từ chối) là hết quyền. Phê duyệt vẫn qua {@code ApprovalEngine.taskForCaller}.
 * Hai lớp chặn đều mở trong lời gọi đó: phạm vi dữ liệu dòng ({@link DataScopeContext}) và luật ĐỌC {@code ACCESS_SCOPE}
 * của cấu hình ({@link #readGranted()} — {@code DocConfiguredAccessService}); luật GHI không đổi.</p>
 *
 * <p>Đường ĐỌC ({@link #read}) mở thêm cho người ĐÃ KÝ / từ chối một bước của chính chứng từ (có dòng DOC_SIGNATURE): ký
 * xong FE nạp lại chi tiết — không mở thì người vừa ký nhận "không tìm thấy chứng từ" và form trống.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocAssignedSignerAccess {

    private static final ThreadLocal<Boolean> READ_GRANTED = new ThreadLocal<>();

    private final DocHeaderRepository docHeaderRepository;
    private final DocSignPermission signPermission;
    private final DocSignatureRepository signatureRepository;

    /** Ghi (Phê duyệt / Từ chối): chỉ người được giao bước đang mở. */
    public <T> T run(Long docHeaderId, Supplier<T> action) {
        return run(docHeaderId, action, false);
    }

    /** Đọc (chi tiết, form, bản in, hình thức duyệt): người được giao bước đang mở hoặc người đã ký chứng từ. */
    public <T> T read(Long docHeaderId, Supplier<T> action) {
        return run(docHeaderId, action, true);
    }

    private <T> T run(Long docHeaderId, Supplier<T> action, boolean pastSigners) {
        if (docHeaderId == null || DataScopeContext.isBypassed() || docHeaderRepository.existsActiveById(docHeaderId)) {
            try {
                return action.get();
            } catch (DocConfiguredAccessService.DocAccessDeniedException denied) {
                // Hàng trong phạm vi dữ liệu nhưng luật ĐỌC ACCESS_SCOPE chặn (vd người ký đích danh SIGNER_ROLE ngoài kho của
                // chứng từ — phase XC 30/10): người được giao / đã ký vẫn xem + ký. Lời gọi trước đã rollback (chặn trước engine).
                if (docHeaderId == null || DataScopeContext.isBypassed() || !signerOf(docHeaderId, pastSigners)) {
                    throw denied;
                }
                log.info("Chứng từ {}: luật đọc ACCESS_SCOPE chặn nhưng người đăng nhập được giao / đã ký một bước ⇒ cho xem/ký",
                        docHeaderId);
                return granted(action);
            }
        }
        boolean exists = DataScopeContext.runUnscoped(() -> docHeaderRepository.existsActiveById(docHeaderId));
        if (exists && signerOf(docHeaderId, pastSigners)) {
            log.info("Chứng từ {} ngoài phạm vi dữ liệu nhưng người đăng nhập được giao / đã ký một bước ⇒ cho xem/ký",
                    docHeaderId);
            return granted(action);
        }
        return action.get();
    }

    private boolean signerOf(Long docHeaderId, boolean pastSigners) {
        return signPermission.isAssignedSigner(docHeaderId) || (pastSigners && hasSigned(docHeaderId));
    }

    private static <T> T granted(Supplier<T> action) {
        Boolean outer = READ_GRANTED.get();
        READ_GRANTED.set(Boolean.TRUE);
        try {
            return DataScopeContext.runUnscoped(action);
        } finally {
            if (outer == null) {
                READ_GRANTED.remove();
            } else {
                READ_GRANTED.set(outer);
            }
        }
    }

    private boolean hasSigned(Long docHeaderId) {
        String username = CoreUtils.getUsername();
        return username != null && !username.isBlank() && signatureRepository
                .existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase(AppConstants.DocOwnerTable.DOC_HEADER, docHeaderId, username);
    }

    /** Đang trong lời gọi của người được giao bước ký ⇒ luật ĐỌC ACCESS_SCOPE cho qua (luật ghi vẫn áp). */
    public static boolean readGranted() {
        return Boolean.TRUE.equals(READ_GRANTED.get());
    }
}
