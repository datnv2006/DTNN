package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DataPermissionRuleDto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Bọc danh sách rule hiệu lực để serialize/deserialize qua Redis.
 * Cần một type cụ thể (không dùng List trực tiếp) vì {@code RedisHelper.get(key, Class)} yêu cầu class đích.
 *
 * @author system
 * @since 2026-08-04
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EffectiveRules {

    private List<DataPermissionRuleDto> rules;
}
