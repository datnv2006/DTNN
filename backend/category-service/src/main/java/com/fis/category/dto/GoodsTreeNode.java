package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsTreeNode {

    private Long id;
    private String code;
    private String name;
    private Integer manageSerial;
    private String riceType;
    private String brokenRate;
    private String preservationMethod;
    private Long storageDuration;
    private String scope;
    private Integer sortOrder;
    private Integer status;
    private Long parentId;
    @Builder.Default
    private List<GoodsTreeNode> children = new ArrayList<>();

}
