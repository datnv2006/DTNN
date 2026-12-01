package com.fis.category.controller;

import com.fis.category.service.GoodsAttrValueService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/attribute-value")
@RequiredArgsConstructor
@Tag(name = "GoodsAttributeValueController", description = "Quản lý giá trị sẵn có của thuộc tính")
public class GoodsAttributeValueController {
    private final GoodsAttrValueService goodsAttrValueService;


    @GetMapping("/by-attribute/{attributeId}")
    @Operation(summary = "Lấy danh sách giá trị sẵn có của 1 thuộc tính ")
    public ResponseEntity<Object> getByAttributeId(@PathVariable("attributeId") Long attributeId){
        return ResponseBuilder.ok(goodsAttrValueService.getValuesByAttributeId(attributeId));
    }


    @GetMapping("/by-goods/{goodsId}")
    @Operation(summary = "Lấy danh sách giá trị sẵn có của tất cả các thuộc tính của sản phẩm")
    public ResponseEntity<Object> getByGoodsId(@PathVariable("goodsId") Long goodsId){
        return ResponseBuilder.ok(goodsAttrValueService.getValuesByGoodsId(goodsId));
    }
}
