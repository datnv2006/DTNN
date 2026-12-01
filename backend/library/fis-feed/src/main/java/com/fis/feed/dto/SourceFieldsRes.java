package com.fis.feed.dto;

import java.util.List;

/** Trường có thể chọn của một nguồn: vùng đầu + từng lưới. */
public record SourceFieldsRes(List<Item> header, List<Grid> grids) {

    public record Item(String ref, String label) {
    }

    public record Grid(String gridKey, String label, List<Item> fields) {
    }
}
