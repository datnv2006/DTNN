package com.fis.common.model;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
public record Pair<L, R>(L left, R right) {
    
    public static <L, R> Pair<L, R> of(L left, R right) {
        return new Pair<>(left, right);
    }
}
