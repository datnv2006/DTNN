package com.fis.report.utils;

import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class ReportParameterRulesTest {
    private ReportParameter parameter(String name, String rules) {
        var p = new ReportParameter();p.setName(name);p.setHiddenName(name);p.setScriptOnChange(rules);return p;
    }

    @Test void legacyReloadTargetsDoNotBecomeValidationRules() {
        var p=parameter("p_TIME","p_OrgUnitId,p_CapDonVi");
        assertThat(ReportParameterRules.of(p).isEmpty()).isTrue();
        assertThatCode(()->ReportParameterRules.validate(List.of(p),Map.of(),true)).doesNotThrowAnyException();
    }

    @Test void searchOptionalDecisionIsRequiredForExportAndCreate() {
        var p=parameter("Quyết định của Cục","{\"reportParamRules\":1,\"requiredOnCreate\":true,\"requiredOnExport\":true,\"requiredMessage\":\"Vui lòng nhập Quyết định của Cục.\"}");
        var params=List.of(p);Map<String,Object> empty=Map.of();
        for(boolean create:List.of(true,false))assertThatThrownBy(()->ReportParameterRules.validate(params,empty,create))
                .isInstanceOf(ValidationException.class).hasMessage("Vui lòng nhập Quyết định của Cục.");
    }

    @Test void decisionDateAcceptsBothWireFormatsAndRejectsFutureDates() {
        var p=parameter("p_NgayBH","{\"reportParamRules\":1,\"maxToday\":true}");
        for(Object date:List.of("08/04/2025","2025-04-08T00:00:00.000Z",LocalDate.of(2025,4,8)))
            assertThatCode(()->ReportParameterRules.validate(List.of(p),Map.of("p_NgayBH",date),false)).doesNotThrowAnyException();
        var params=List.of(p);Map<String,Object> future=Map.of("p_NgayBH",LocalDate.now().plusDays(1));
        assertThatThrownBy(()->ReportParameterRules.validate(params,future,false)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(()->ReportParameterRules.dateOf("31/02/2025")).isInstanceOf(ValidationException.class);
    }

    @Test void decisionLengthUsesCharactersAndRejectsOverOneHundred() {
        var p=parameter("p_SoQD","{\"reportParamRules\":1,\"maxLength\":100}");
        assertThatCode(()->ReportParameterRules.validate(List.of(p),Map.of("p_SoQD","Đ".repeat(100)),true)).doesNotThrowAnyException();
        var params=List.of(p);Map<String,Object> tooLong=Map.of("p_SoQD","Đ".repeat(101));
        assertThatThrownBy(()->ReportParameterRules.validate(params,tooLong,true)).isInstanceOf(ValidationException.class);
    }

    @Test void saltPreservationRejectsAnnualAndAllPeriods() {
        var p=parameter("p_CHUKYBC","{\"reportParamRules\":1,\"allowedValues\":[\"T\",\"Q\"]}");
        for(String period:List.of("T","Q"))assertThatCode(()->ReportParameterRules.validate(List.of(p),Map.of("p_CHUKYBC",period),false)).doesNotThrowAnyException();
        var params=List.of(p);
        for(String period:List.of("N","ALL")){
            Map<String,Object> values=Map.of("p_CHUKYBC",period);
            assertThatThrownBy(()->ReportParameterRules.validate(params,values,false)).isInstanceOf(ValidationException.class);
        }
    }

    @Test void lossReportNumberUsesExportYearWithoutChangingOtherReports() {
        var p=parameter("p_NamXuat","{\"reportParamRules\":1,\"periodYear\":true}");
        var instance=new ReportInstance();
        ReportParameterRules.applyPeriod(instance,List.of(p),Map.of("p_NamXuat","01/01/2025"));
        assertThat(instance.getPeriodType()).isEqualTo("N");assertThat(instance.getTime()).isEqualTo(LocalDate.of(2025,1,1));
        assertThat(ReportParameterRules.viewOnly(List.of(parameter("org","{\"reportParamRules\":1,\"reportView\":{\"viewOnly\":true}}")))).isTrue();
    }

    @Test void maintenanceMonthDefaultRemainsDynamicAcrossDecemberAndJanuary() {
        var p=parameter("p_TIME","{\"reportParamRules\":1,\"defaultExpr\":\"NEXT_MONTH\"}");
        p.setDefaultValue("01/11/2026");
        assertThat(ReportParameterRules.defaultDate(p,Map.of(),LocalDate.of(2026,12,31))).isEqualTo(LocalDate.of(2027,1,1));
        assertThat(ReportParameterRules.defaultDate(p,Map.of(),LocalDate.of(2027,1,15))).isEqualTo(LocalDate.of(2027,2,1));
    }

    @Test void legacyParametersKeepTheirConfiguredDefaults() {
        var p=parameter("p_TIME","p_OrgUnitId");
        assertThat(ReportParameterRules.defaultDate(p,Map.of(),LocalDate.of(2026,12,31))).isNull();
    }

    @Test void reportViewFlagsAndTextsAreReadFromAnyParameterAndDefaultToOff() {
        var org=parameter("org","{\"reportParamRules\":1,\"reportView\":{\"cancel\":true,\"duplicateMessage\":\"Đã tồn tại {org}\"}}");
        var period=parameter("p_CHUKYBC","{\"reportParamRules\":1}");
        assertThat(ReportParameterRules.viewFlag(List.of(period,org),"cancel")).isTrue();
        assertThat(ReportParameterRules.viewFlag(List.of(period,org),"scopeCheck")).isFalse();
        assertThat(ReportParameterRules.viewText(List.of(period,org),"duplicateMessage")).isEqualTo("Đã tồn tại {org}");
        assertThat(ReportParameterRules.viewText(List.of(period,org),"minimumCreateMessage")).isNull();
        var legacy=parameter("p_TIME","p_OrgUnitId");
        assertThat(ReportParameterRules.viewFlag(List.of(legacy),"cancel")).isFalse();
        assertThat(ReportParameterRules.viewText(List.of(),"duplicateMessage")).isNull();
    }

    @Test void previousPeriodDefaultsRespectQuarterAndYearBoundaries() {
        var p=parameter("p_TIME","{\"reportParamRules\":1,\"defaultExpr\":\"PREVIOUS_PERIOD\",\"periodParam\":\"p_CHUKYBC\"}");
        assertThat(ReportParameterRules.defaultDate(p,Map.of("p_CHUKYBC","Q"),LocalDate.of(2026,1,15))).isEqualTo(LocalDate.of(2025,10,1));
        assertThat(ReportParameterRules.defaultDate(p,Map.of("p_CHUKYBC","T"),LocalDate.of(2026,1,15))).isEqualTo(LocalDate.of(2025,12,1));
        assertThat(ReportParameterRules.defaultDate(p,Map.of("p_CHUKYBC","ALL"),LocalDate.of(2026,1,15))).isNull();
    }
}
