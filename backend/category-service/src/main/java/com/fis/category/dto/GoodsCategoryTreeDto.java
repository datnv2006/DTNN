package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GoodsCategoryTreeDto {

    private Long id;
    private String code;
    private String name;
    private String description;
    private String ministryCode;
    private String ministryName;
    private List<String> ministryCodes;
    private Integer status;
    @Builder.Default
    private List<GoodsTreeNode> goodsList = new ArrayList<>();
}
