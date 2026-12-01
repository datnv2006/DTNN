package com.fis.feed.listener.testentity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "STOCK_INVENTORY")
public class TestStockInventory {
    @Id
    @Column(name = "STOCK_INVENTORY_ID")
    public Long id;

    @Column(name = "TOTAL_QTY")
    public Long qty;
}
