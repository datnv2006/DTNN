package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Tra đích liên kết của nhiều chứng từ cùng lúc (một trang danh sách) theo một số vai. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocRefLinkRequest {

    /** Các dòng của trang danh sách. */
    private List<Long> docHeaderIds;

    /** Vai liên kết cần tra — lấy từ CLICK_TARGET của các cột REF_DOC. */
    private List<String> linkTypes;
}
