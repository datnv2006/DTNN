package com.fis.inventory.specification;

import com.fis.inventory.entity.EquipmentMaintenance;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lọc Loại bảo hành / bảo dưỡng theo sheet BA: bảng quy mã cũ→mới KHÁC nhau theo SERVICE_TYPE (PERIODIC = 1 ở Bảo hành,
 * = 0 ở Bảo dưỡng), mỗi tab lọc theo cả mã cũ lẫn mã mới.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class EquipmentMaintenanceWarrantyTypeSpecificationTest {

    private final Root<EquipmentMaintenance> root = mock(Root.class);
    private final CriteriaQuery<?> query = mock(CriteriaQuery.class);
    private final CriteriaBuilder cb = mock(CriteriaBuilder.class);
    private final Path path = mock(Path.class);
    private final Predicate predicate = mock(Predicate.class);

    private void assertFilter(String serviceType, String input, List<String> expectedCodes) {
        when(root.get("warrantyType")).thenReturn(path);
        when(path.in(expectedCodes)).thenReturn(predicate);

        Predicate result = EquipmentMaintenanceSpecification.hasWarrantyType(serviceType, input)
                .toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(path).in(expectedCodes);
    }

    @Test
    void warrantyTabMatchesNewAndOldCodes() {
        assertFilter("WARRANTY", "1", List.of("1", "PERIODIC", "DINH_KY"));
    }

    @Test
    void warrantyTabOldCodeAlsoReachesNewCode() {
        assertFilter("WARRANTY", "REPAIR", List.of("3", "REPAIR", "SUA_CHUA"));
    }

    @Test
    void maintenanceTabUsesItsOwnMapping() {
        // PERIODIC ở Bảo dưỡng là 0 (khác Bảo hành là 1).
        assertFilter("MAINTENANCE", "0", List.of("0", "PERIODIC"));
    }

    @Test
    void maintenanceTabOldCodes() {
        assertFilter("MAINTENANCE", "THEO_HD", List.of("3", "THEO_HD"));
        assertFilter("MAINTENANCE", "4", List.of("4", "INCIDENT_WARRANTY"));
    }

    @Test
    void unknownServiceTypeDoesNotGuessMeaningOfNumericCode() {
        assertFilter(null, " 1 ", List.of("1"));
    }

    @Test
    void blankDoesNotFilter() {
        Predicate all = mock(Predicate.class);
        when(cb.conjunction()).thenReturn(all);

        assertThat(EquipmentMaintenanceSpecification.hasWarrantyType("WARRANTY", " ").toPredicate(root, query, cb))
                .isSameAs(all);
        assertThat(EquipmentMaintenanceSpecification.hasWarrantyType("WARRANTY", null).toPredicate(root, query, cb))
                .isSameAs(all);
    }
}
