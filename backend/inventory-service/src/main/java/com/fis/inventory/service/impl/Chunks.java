package com.fis.inventory.service.impl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/** Chia danh sách id thành lô ≤ 900 cho mệnh đề IN (Oracle ORA-01795: tối đa 1000 phần tử). */
final class Chunks {

    static final int SIZE = 900;

    private Chunks() {
    }

    /** Gọi {@code query} cho từng lô id rồi gộp kết quả. */
    static <T, R> List<R> apply(Collection<T> ids, Function<List<T>, ? extends Collection<R>> query) {
        List<T> all = List.copyOf(ids);
        List<R> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i += SIZE) {
            out.addAll(query.apply(all.subList(i, Math.min(all.size(), i + SIZE))));
        }
        return out;
    }
}
