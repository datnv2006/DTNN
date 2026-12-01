package com.fis.approval.engine;

/**
 * Họ tên + chức vụ người ký để ghi {@code DOC_SIGNATURE.SIGNER_NAME/POSITION} và in ở ô ký. Tuỳ chọn: service không
 * cài thì ghi tên đăng nhập, không có chức vụ.
 */
public interface SignerDirectory {

    String displayName(String username);

    String position(String username);
}
