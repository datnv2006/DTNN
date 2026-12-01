package com.fis.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneId;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ZoneIdConstants {
    
    public static final ZoneId ASIA_HO_CHI_MINH = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final ZoneId UTC = ZoneId.of("UTC");
    public static final ZoneId GMT_PLUS_7 = ZoneId.of("GMT+7");
}
