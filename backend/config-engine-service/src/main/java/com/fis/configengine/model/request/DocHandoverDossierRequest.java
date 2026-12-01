package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body của {@code POST /business-minutes/handover-dossier-rows}: chứng từ của một Biên bản bàn giao hồ sơ.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocHandoverDossierRequest {

    /** Số biên bản bàn giao hồ sơ ({@code DOC_HEADER.DOC_NO} của BBBGHSO). */
    private String docNo;
}
