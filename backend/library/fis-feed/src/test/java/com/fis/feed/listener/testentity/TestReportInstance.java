package com.fis.feed.listener.testentity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "REPORT_INSTANCE")
public class TestReportInstance {
    @Id
    @Column(name = "REPORT_INSTANCE_ID")
    public Long id;

    @Column(name = "REPORT_CONFIG_ID")
    public Long configId;
}
