package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;

import com.fis.bpm.client.dto.ApprovalStepDefDto;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Vai hiệu lực của bước theo kho: khớp ĐÚNG kho, không leo cha/con; không khớp thì dùng vai mặc định. */
class StepRoleTest {

    /** rows = lặp bộ ba (warehouseId, signRole, scopeLevel). */
    static ApprovalStepDefDto step(String role, String scope, Object... rows) {
        ApprovalStepDefDto s = new ApprovalStepDefDto();
        s.setStepKey("k");
        s.setSignRole(role);
        s.setScopeLevel(scope);
        for (int i = 0; i < rows.length; i += 3) {
            var r = new ApprovalStepDefDto.WarehouseSignRole();
            r.setWarehouseId((Long) rows[i]);
            r.setSignRole((String) rows[i + 1]);
            r.setScopeLevel((String) rows[i + 2]);
            s.getSignRoleByWarehouse().add(r);
        }
        return s;
    }

    @Test
    void exactMatchUsesRowRoleAndScope() {
        var s = step("DIRECTOR", "BRANCH", 12L, "DEPUTY", "SITE", 13L, "KEEPER", null);
        assertThat(StepRole.effective(s, 12L)).isEqualTo(new StepRole("DEPUTY", "SITE", true));
        // dòng để trống Cấp = Cấp trống, KHÔNG thừa hưởng Cấp mặc định của bước
        assertThat(StepRole.effective(s, 13L)).isEqualTo(new StepRole("KEEPER", null, true));
    }

    @Test
    void noMatchOrNoWarehouseFallsBackToDefault() {
        var s = step("DIRECTOR", "BRANCH", 12L, "DEPUTY", "SITE");
        assertThat(StepRole.effective(s, 99L)).isEqualTo(new StepRole("DIRECTOR", "BRANCH", false));
        assertThat(StepRole.effective(s, null)).isEqualTo(new StepRole("DIRECTOR", "BRANCH", false));
        assertThat(StepRole.effective(step("DIRECTOR", "BRANCH"), 12L).byWarehouse()).isFalse();
    }

    @Test
    void parentOrChildWarehouseIsNotMatched() {
        // kho 12 khai; hồ sơ ở kho con (121) hoặc kho cha (1) KHÔNG ăn theo — chỉ so id, không đụng cây kho
        var s = step("DIRECTOR", "BRANCH", 12L, "DEPUTY", "SITE");
        assertThat(StepRole.effective(s, 121L).signRole()).isEqualTo("DIRECTOR");
        assertThat(StepRole.effective(s, 1L).signRole()).isEqualTo("DIRECTOR");
    }

    @Test
    void emptyOrNullListFallsBackToDefault() {
        var s = step("DIRECTOR", "BRANCH");
        s.setSignRoleByWarehouse(List.of());
        assertThat(StepRole.effective(s, 12L).signRole()).isEqualTo("DIRECTOR");
        s.setSignRoleByWarehouse(null);
        assertThat(StepRole.effective(s, 12L).signRole()).isEqualTo("DIRECTOR");
    }

    @Test
    void overrideFor_dropsTemplateOnlyWhenRoleIsByWarehouse() {
        var tpl = new ApproverOverride("*", "k", "MANUAL", null, null, "x");
        var own = new ApproverOverride("DOC_HEADER:5", "k", "MANUAL", null, null, "y");
        var byWh = new StepRole("A", null, true);
        var dflt = new StepRole("A", null, false);
        assertThat(byWh.overrideFor(tpl)).isNull();
        assertThat(byWh.overrideFor(own)).isSameAs(own);
        assertThat(dflt.overrideFor(tpl)).isSameAs(tpl);
        assertThat(byWh.overrideFor(null)).isNull();
    }
}
