package com.fis.approval.sim;

/** {@code GET /sim-sign/config}: FE chọn luồng ký SIM hay luồng PIN cũ, và có hiện ô PIN trên web không. */
public record SimSignConfig(boolean enabled, boolean pinOnWeb, String sourceSystem) {
}
