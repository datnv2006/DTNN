package com.fis.category.service;

public interface DocNoGenerator {

    /**
     * Sinh số/mã tiếp theo từ bảng DOC_NO_SEQUENCE.
     *
     * @param prefix    Tiền tố mã, vd: "QCVN"
     * @param table     Tên bảng, vd: "REGULATION_TYPES"
     * @param direction Chiều chứng từ (hoặc "NONE")
     * @param year      Năm (nếu là 0 hoặc null thì không format năm vào mã)
     * @param width     Độ dài phần số padding 0, vd: 4 -> 0001
     * @return Mã đã được format chuẩn, vd: "QCVN_0001"
     */
    String nextCode(String prefix, String table, String direction, Integer year, int width);
}
