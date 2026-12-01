package com.fis.inventory.service.impl;

import com.fis.inventory.entity.QualityCriteriaItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Màn Yêu cầu chất lượng chỉ gửi chuỗi Yêu cầu ⇒ lưu chỉ tiêu phải suy luật để Phiếu kiểm nghiệm tự chấm. */
class QualityCriteriaRuleFromRequirementTest {

    private static QualityCriteriaItem item(String requirement, String ruleType) {
        QualityCriteriaItem item = new QualityCriteriaItem();
        item.setRequirement(requirement);
        item.setRuleType(ruleType);
        QualityCriteriaServiceImpl.fillRuleFromRequirement(item);
        return item;
    }

    @Test
    void lessOrEqualRequirementBecomesMaxRule() {
        QualityCriteriaItem moisture = item("≤ 14", null);
        assertThat(moisture.getRuleType()).isEqualTo("MAX");
        assertThat(moisture.getRuleMax()).isEqualByComparingTo(new BigDecimal("14"));
        assertThat(item("<= 1,5", null).getRuleMax()).isEqualByComparingTo(new BigDecimal("1.5"));
    }

    @Test
    void greaterOrEqualRequirementBecomesMinRule() {
        QualityCriteriaItem purity = item("≥ 97,5", "");
        assertThat(purity.getRuleType()).isEqualTo("MIN");
        assertThat(purity.getRuleMin()).isEqualByComparingTo(new BigDecimal("97.5"));
    }

    @Test
    void textualRequirementAndExistingRuleAreLeftUntouched() {
        assertThat(item("Màu trắng đặc trưng", null).getRuleType()).isNull();
        QualityCriteriaItem kept = item("≤ 14", "ENUM");
        assertThat(kept.getRuleType()).isEqualTo("ENUM");
        assertThat(kept.getRuleMax()).isNull();
    }
}
