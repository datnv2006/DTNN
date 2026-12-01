package com.fis.feed.listener.testentity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "DOC_HEADER")
public class TestDocHeader {
    @Id
    @Column(name = "DOC_HEADER_ID")
    public Long id;

    @Column(name = "DOC_TYPE_CODE")
    public String type;
}
