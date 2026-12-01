package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body của {@code POST /business-minutes/{id}/start-execution} — Chi cục bắt đầu thực hiện nhập hàng. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocStartBranchRequest {

    /** Chi cục ({@code WAREHOUSE.WAREHOUSE_ID}) trong lưới của Quyết định sinh nhánh. */
    private Long branchUnitId;
}
