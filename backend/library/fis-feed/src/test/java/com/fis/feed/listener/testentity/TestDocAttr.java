package com.fis.feed.listener.testentity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Entity giả của DOC_ATTR: tên thuộc tính Java KHÁC tên cột để chứng minh listener lấy giá trị theo TÊN CỘT. */
@Entity
@Table(name = "DOC_ATTR")
public class TestDocAttr {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DOC_ATTR_ID")
    public Long id;

    @Column(name = "DOC_HEADER_ID")
    public Long ownerDocument;

    @Column(name = "FIELD_KEY")
    public String key;
}
