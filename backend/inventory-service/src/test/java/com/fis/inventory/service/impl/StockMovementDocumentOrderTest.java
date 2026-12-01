package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockMovementDocumentDto;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class StockMovementDocumentOrderTest {
    private final StockMovementDocumentOrder order = new StockMovementDocumentOrder(TestCatalogs.apDomain());
    @Test void foodAndSaltImportsFollowTheSixteenPrototypeSteps() {
        assertOrder("Lương thực, muối", "IMPORT", "QDNH,LNK,BBBGK,BBNTBQ,BBBGHS,PKTCL,BBLM,BBBGM,BBTLDKT,BKCH,PNK,PKNCL,BBNDK,BBKTNK,BBDC,BBXNKL");
    }
    @Test void equipmentImportsFollowTheEighteenPrototypeSteps() {
        assertOrder("Vật tư, thiết bị", "IMPORT", "QDNH,LNK,BBBGK,BBNTBQ,BBBGHSKT,BBKTKT,BBKTNQ,BBLDVH,BBLM_VT,BBBGM_VT,BBTGN_VT,PKTCL_VT,PNK,NHVK,BBKTCTCL,BBGN,BBDC,BBXNKL");
    }
    @Test void foodAndSaltExportsFollowTheElevenPrototypeSteps() {
        assertOrder("Muối", "EXPORT", "QDXH,LXK,BBLM,BBBGM,PKNCL,BKCH_X,PXK,BBGN_X,BBTK,BBHD,BCKQ");
    }
    @Test void equipmentExportsFollowTheTenPrototypeSteps() {
        assertOrder("Vật tư, thiết bị", "EXPORT", "QDXH,LXK,BBKTNQ_X,BBKTVH,PKNVT_X,BBBGHS_X,PXK,XHTT,BBGN_X,BCKQ");
    }
    @Test void savedNamesDisambiguateLegacyCodesAndUnknownDocumentsAreKept() {
        var docs = List.of(doc(3L, "BBKTKT", "Biên bản kiểm tra các chỉ tiêu chất lượng", "2026-01-01"),
                doc(1L, "BBKTKT", "Biên bản kiểm tra kỹ thuật", "2026-10-12"),
                doc(2L, "PNK", "Phiếu nhập kho", "2026-06-01"),
                doc(4L, "CUSTOM", "Chứng từ bổ sung", null),
                doc(5L, "CUSTOM_QD", "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho", "2026-12-01"));
        assertThat(order.sort(docs, "Vật tư, thiết bị", "IMPORT"))
                .extracting(StockMovementDocumentDto::id).containsExactly(5L, 1L, 2L, 3L, 4L);
    }
    @Test void repeatedSavedDocumentsHaveStableOrderWithinTheSameStep() {
        var docs = List.of(doc(3L,"BBLM","Biên bản lấy mẫu",null),
                doc(2L,"BBLM","Biên bản lấy mẫu","2026-10-12"),
                doc(1L,"BBLM","Biên bản lấy mẫu","2026-10-12"));
        assertThat(order.sort(docs,"Lương thực","IMPORT"))
                .extracting(StockMovementDocumentDto::id).containsExactly(1L,2L,3L);
    }
    private void assertOrder(String category, String direction, String codes) {
        List<String> expected = List.of(codes.split(","));
        List<StockMovementDocumentDto> docs = new ArrayList<>();
        for (int i = 0; i < expected.size(); i++) {
            String code = expected.get(i);
            // Creation dates and incoming order both oppose the prototype's process order.
            docs.add(doc((long)i + 1, code, code, LocalDate.of(2026,10,12).minusDays(i).toString()));
        }
        Collections.reverse(docs);
        assertThat(order.sort(docs, category, direction))
                .extracting(StockMovementDocumentDto::docTypeCode).containsExactlyElementsOf(expected);
    }
    private StockMovementDocumentDto doc(Long id, String code, String name, String date) {
        return new StockMovementDocumentDto(id,code,name,code + "/" + id,date,"tester");
    }
}
