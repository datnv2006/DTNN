package com.fis.configengine.specification;

import com.fis.configengine.specification.DocHeaderSpecification.SearchField;
import org.junit.jupiter.api.Test;

import java.time.format.DateTimeParseException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lọc Từ–Đến theo trường ngày lưu ở DOC_ATTR có thể kèm giờ (Thời gian giao nhận hàng, ISO yyyy-MM-ddTHH:mm) — checklist xuất
 * hàng 1.10: cận trên "đến ngày" phải là hết ngày để không loại bản ghi trong ngày đó.
 */
class DocHeaderSpecificationDateTimeTest {

    private static final SearchField FIELD = new SearchField("HANDOVER_TIME", null, null, "DATE", "BETWEEN");

    @Test
    void upperBoundCoversTheWholeDay() {
        String upper = DocHeaderSpecification.endOfDayBound("2026-10-05");

        assertThat(upper).isEqualTo("2026-10-05T23:59:59")
                .isGreaterThanOrEqualTo("2026-10-05T14:30")
                .isGreaterThanOrEqualTo("2026-10-05")
                .isLessThan("2026-10-06");
    }

    @Test
    void lowerBoundStillWorksOnDateOnlyAndDateTimeValues() {
        Object lower = DocHeaderSpecification.parseValue(FIELD, "2026-10-05");

        assertThat((String) lower).isEqualTo("2026-10-05")
                .isLessThanOrEqualTo("2026-10-05T00:00")
                .isGreaterThan("2026-10-04T23:59");
    }

    @Test
    void invalidTextIsRejected() {
        assertThatThrownBy(() -> DocHeaderSpecification.endOfDayBound("05/10/2026")).isInstanceOf(DateTimeParseException.class);
    }
}
