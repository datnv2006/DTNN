package com.fis.configengine.service.approval;

import com.fis.approval.engine.SignerDirectory;
import com.fis.configengine.service.UserDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Cầu nối từ {@link UserDirectory} (cấu hình-engine) sang {@link SignerDirectory} (library/fis-approval).
 * Engine tự gọi khi ghi {@code DOC_SIGNATURE.SIGNER_NAME/POSITION} — service không cần truyền tay từng dòng.
 *
 * <p>Tuỳ chọn: nếu service chưa cài {@code UserDirectory} hoặc profile không kích hoạt thì
 * {@code ApprovalEngine} tự rơi về tên đăng nhập, không có chức vụ (xem javadoc {@link SignerDirectory}).</p>
 */
@Component
@RequiredArgsConstructor
public class DocSignerDirectory implements SignerDirectory {

    private final UserDirectory userDirectory;

    @Override
    public String displayName(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return userDirectory.displayName(username);
    }

    @Override
    public String position(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return userDirectory.findByUsername(username)
                .map(UserDirectory.UserProfile::positionName)
                .orElse(null);
    }
}
