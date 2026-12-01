package com.fis.report.service;

import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncUserRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.repository.ReportQualityRepository;
import com.fis.report.service.impl.ReportQualityScopeServiceImpl;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Đơn vị của người dùng lấy từ đơn vị tổ chức ({@code SYNC_USER.ORG_UNIT_ID} — thứ chọn ở màn Quản lý
 * người dùng), không lấy từ {@code SYNC_USER.WAREHOUSE_ID}.
 */
class ReportQualityScopeServiceTest {

    private final SyncUserRepository userRepository = mock(SyncUserRepository.class);
    private final ReportQualityRepository repository = mock(ReportQualityRepository.class);
    private ReportQualityScopeService service;

    @BeforeEach
    void setUp() {
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage("qualityReport.unit.notAssigned")).thenReturn("unit-not-assigned");
        when(messageHelper.getMessage("qualityReport.scope.denied")).thenReturn("scope-denied");
        service = new ReportQualityScopeServiceImpl(userRepository, repository, messageHelper);
    }

    @Test
    void resolvesCurrentUnitFromUsersOrgUnit() {
        // Người dùng thuộc thẳng một Chi cục, không có WAREHOUSE_ID.
        SyncUser user = SyncUser.builder().username("tester").orgUnitId(10L).build();
        ReportQualityUnitDto branch = unit(10L, "BRANCH", 1L);
        ReportQualityUnitDto dept = unit(1L, "DEPT", null);
        when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        when(repository.findUnitAncestors(10L)).thenReturn(rows(branch, dept));

        try (MockedStatic<CoreUtils> coreUtils = mockStatic(CoreUtils.class)) {
            coreUtils.when(CoreUtils::getUsername).thenReturn("tester");
            assertThat(service.currentUnit()).isEqualTo(branch);
        }
    }

    @Test
    void userOfDepartmentBelongsToNearestReportingUnitAbove() {
        // Người dùng thuộc phòng KTBQ (id 20) của Chi cục 10: truy vấn chỉ trả các cấp lập báo cáo phía trên.
        SyncUser user = SyncUser.builder().username("tester").orgUnitId(20L).build();
        ReportQualityUnitDto branch = unit(10L, "BRANCH", 1L);
        when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        when(repository.findUnitAncestors(20L)).thenReturn(rows(branch, unit(1L, "DEPT", null)));

        try (MockedStatic<CoreUtils> coreUtils = mockStatic(CoreUtils.class)) {
            coreUtils.when(CoreUtils::getUsername).thenReturn("tester");
            assertThat(service.currentUnit()).isEqualTo(branch);
        }
    }

    @Test
    void rejectsUserWithoutOrgUnit() {
        when(userRepository.findByUsername("tester"))
                .thenReturn(Optional.of(SyncUser.builder().username("tester").warehouseId(122L).build()));

        try (MockedStatic<CoreUtils> coreUtils = mockStatic(CoreUtils.class)) {
            coreUtils.when(CoreUtils::getUsername).thenReturn("tester");
            assertThatThrownBy(service::currentUnit)
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("unit-not-assigned");
        }
    }

    @Test
    void rejectsUserWhoseOrgUnitHasNoReportingUnitAbove() {
        SyncUser user = SyncUser.builder().username("tester").orgUnitId(99L).build();
        when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        when(repository.findUnitAncestors(99L)).thenReturn(List.of());

        try (MockedStatic<CoreUtils> coreUtils = mockStatic(CoreUtils.class)) {
            coreUtils.when(CoreUtils::getUsername).thenReturn("tester");
            assertThatThrownBy(service::currentUnit)
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("unit-not-assigned");
        }
    }

    @Test
    void exposesDescendantsParentAndScopeGuard() {
        ReportQualityUnitDto current = unit(1L, "DEPT", null);
        ReportQualityUnitDto child = unit(10L, "BRANCH", 1L);
        when(userRepository.findByUsername("tester"))
                .thenReturn(Optional.of(SyncUser.builder().username("tester").orgUnitId(1L).build()));
        when(repository.findUnitAncestors(1L)).thenReturn(rows(current));
        when(repository.findUnitById(1L)).thenReturn(rows(current));
        when(repository.findUnitById(10L)).thenReturn(rows(child));
        when(repository.findUnitSubtree(1L)).thenReturn(rows(current, child));

        try (MockedStatic<CoreUtils> coreUtils = mockStatic(CoreUtils.class)) {
            coreUtils.when(CoreUtils::getUsername).thenReturn("tester");
            assertThat(service.descendantIds(1L)).containsExactly(1L, 10L);
            assertThat(service.parentUnit(10L)).contains(current);
            assertThat(service.requireInScope(10L)).isEqualTo(child);
            assertThatThrownBy(() -> service.requireInScope(999L))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("scope-denied");
        }
    }

    /** Dòng native như Oracle trả về: cột NUMBER là BigDecimal, đúng thứ tự cột của ReportQualityRepository. */
    private static List<Object[]> rows(ReportQualityUnitDto... units) {
        return Arrays.stream(units)
                .map(u -> new Object[]{BigDecimal.valueOf(u.id()), u.code(), u.name(), u.level(),
                        u.parentId() == null ? null : BigDecimal.valueOf(u.parentId()), u.province()})
                .toList();
    }

    private static ReportQualityUnitDto unit(Long id, String level, Long parentId) {
        return new ReportQualityUnitDto(id, "U" + id, "Unit " + id, level, parentId, null);
    }
}
