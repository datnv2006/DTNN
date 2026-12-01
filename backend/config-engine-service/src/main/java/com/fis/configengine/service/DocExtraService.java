package com.fis.configengine.service;

import com.fis.configengine.dto.DocCrossRefDto;

import java.util.List;

/**
 * Bảng con "phụ trợ" dùng chung của chứng từ:
 * <ul>
 *   <li>{@code DOC_CROSS_REF}  — liên kết chéo sang chứng từ khác (số phiếu NK, số bảng kê…)</li>
 * </ul>
 * Cùng cơ chế thay-thế-toàn-bộ như {@code DOC_LINE}/{@code DOC_PARTY} để FE chỉ cần 1 lần PUT.
 */
public interface DocExtraService {



    List<DocCrossRefDto> getLinks(Long docHeaderId);

    void replaceLinks(Long docHeaderId, List<DocCrossRefDto> links);
}
