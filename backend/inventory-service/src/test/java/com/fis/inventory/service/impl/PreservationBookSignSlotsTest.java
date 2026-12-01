package com.fis.inventory.service.impl;

import com.fis.inventory.dto.PreservationBookSignSlotDto;
import com.fis.inventory.entity.DocSignature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** "Bảng chữ ký" 4 ô của bìa Sổ theo dõi bảo quản (So-bao-quan.md 28/10). */
class PreservationBookSignSlotsTest {

    private static DocSignature signature(String role, String result, String signerName, LocalDateTime at) {
        DocSignature signature = new DocSignature();
        signature.setOwnerTable("PRESERVATION_BOOK");
        signature.setOwnerId(7L);
        signature.setSignRole(role);
        signature.setSignResult(result);
        signature.setSignerName(signerName);
        signature.setSignedAt(at);
        return signature;
    }

    private static List<String> statuses(List<PreservationBookSignSlotDto> slots) {
        return slots.stream().map(PreservationBookSignSlotDto::getStatus).toList();
    }

    @Test
    @DisplayName("Luôn đủ 4 ô theo thứ tự bản in: Thủ kho · Trưởng điểm kho · Trưởng phòng KTBQ · Chi cục trưởng")
    void alwaysFourSlotsInPrintOrder() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("DuThao", false, List.of());

        assertThat(slots).extracting(PreservationBookSignSlotDto::getRole)
                .containsExactly("thuKho", "truongDiemKho", "truongPhongKtbq", "ktChiCucTruong");
        assertThat(statuses(slots)).containsOnly("PENDING");
    }

    @Test
    @DisplayName("Chân nào đã ký số thì ô hiện họ tên + giờ ký, còn lại trống (Chờ duyệt dở)")
    void signedLegsShowNameOthersPending() {
        LocalDateTime at = LocalDateTime.of(2026, 10, 29, 9, 30);
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("ChoDuyet", false, List.of(
                signature("thuKho", "SIGNED", "Nguyễn Văn A", at)));

        assertThat(statuses(slots)).containsExactly("SIGNED", "PENDING", "PENDING", "PENDING");
        assertThat(slots.get(0).getSignerName()).isEqualTo("Nguyễn Văn A");
        assertThat(slots.get(0).getSignedAt()).isEqualTo(at);
        assertThat(slots.get(1).getSignerName()).isNull();
    }

    @Test
    @DisplayName("Bị Từ chối ở chân nào thì ô đó là '✕ Từ chối' (REJECTED), các chân sau vẫn trống")
    void rejectedLegShowsRejected() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("TuChoi", false, List.of(
                signature("thuKho", "SIGNED", "Nguyễn Văn A", LocalDateTime.of(2026, 10, 29, 9, 0)),
                signature("truongDiemKho", "REJECTED", "Trần Thị B", LocalDateTime.of(2026, 10, 29, 10, 0))));

        assertThat(statuses(slots)).containsExactly("SIGNED", "REJECTED", "PENDING", "PENDING");
        assertThat(slots.get(1).getSignerName()).isEqualTo("Trần Thị B");
    }

    @Test
    @DisplayName("Sổ Đã duyệt từ trước (chưa ghi nhận từng chân): hiển thị ĐỦ 4 ô đã ký, không có họ tên")
    void legacyApprovedShowsAllFourSigned() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("DaDuyet", false, List.of());

        assertThat(statuses(slots)).containsOnly("SIGNED");
        assertThat(slots).extracting(PreservationBookSignSlotDto::getSignerName).containsOnlyNulls();
    }

    @Test
    @DisplayName("Sổ Đã duyệt có ghi nhận từng chân: hiện đúng dữ liệu ghi nhận, KHÔNG áp luật 'duyệt từ trước'")
    void approvedWithRecordedLegsUsesRecordedData() {
        LocalDateTime at = LocalDateTime.of(2026, 10, 29, 9, 0);
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("DaDuyet", false, List.of(
                signature("thuKho", "SIGNED", "A", at), signature("truongDiemKho", "SIGNED", "B", at),
                signature("truongPhongKtbq", "SIGNED", "C", at), signature("ktChiCucTruong", "SIGNED", "D", at)));

        assertThat(slots).extracting(PreservationBookSignSlotDto::getSignerName).containsExactly("A", "B", "C", "D");
        assertThat(statuses(slots)).containsOnly("SIGNED");
    }

    @Test
    @DisplayName("Đã duyệt có chữ ký nhưng chưa đủ 4 chân (dữ liệu dở): chân nào có thì hiện, chân thiếu vẫn trống — không bịa chữ ký")
    void approvedWithPartialRecordsDoesNotFakeTheRest() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("DaDuyet", false, List.of(
                signature("thuKho", "SIGNED", "A", LocalDateTime.of(2026, 10, 29, 9, 0))));

        assertThat(statuses(slots)).containsExactly("SIGNED", "PENDING", "PENDING", "PENDING");
    }

    @Test
    @DisplayName("Sổ duyệt BÊN NGOÀI (file scan, không ký số): bìa không có chân nào đã ký — không áp luật 'duyệt từ trước'")
    void externallyApprovedBookHasNoSignedLegs() {
        assertThat(statuses(PreservationBookSignSlots.of("DaDuyet", true, List.of()))).containsOnly("PENDING");
    }

    @Test
    @DisplayName("Dòng ký của vai lạ (vd APPROVER của sổ trình trước 17/10) không phải chân ký: bỏ qua")
    void unknownRolesAreIgnored() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("TuChoi", false, List.of(
                signature("APPROVER", "REJECTED", "Người duyệt cũ", LocalDateTime.of(2026, 10, 1, 9, 0))));

        assertThat(statuses(slots)).containsOnly("PENDING");
    }

    @Test
    @DisplayName("Cùng một chân có nhiều dòng ký: lấy dòng sau cùng; họ tên trống/khoảng trắng → null")
    void latestRowWinsAndBlankNameBecomesNull() {
        List<PreservationBookSignSlotDto> slots = PreservationBookSignSlots.of("ChoDuyet", false, List.of(
                signature("thuKho", "SIGNED", "Cũ", LocalDateTime.of(2026, 10, 28, 9, 0)),
                signature("thuKho", "SIGNED", "   ", LocalDateTime.of(2026, 10, 29, 9, 0))));

        assertThat(slots.get(0).getStatus()).isEqualTo("SIGNED");
        assertThat(slots.get(0).getSignerName()).isNull();
    }
}
