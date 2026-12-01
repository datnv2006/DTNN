package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;

/** Khung chữ ký đề xuất (ĐT §8.1 viTri / §10): có/không mốc, nhiều lần xuất hiện, trang xoay, trang cuối. */
class SimSignPdfTest {

    private static final PDRectangle A4 = PDRectangle.A4;

    /** Mỗi trang là danh sách (chữ, x, y) vẽ ngang; {@code rotate} là /Rotate của trang. */
    private record Text(String text, float x, float y) {
    }

    private static byte[] pdf(int rotate, boolean verticalInUserSpace, Text[]... pages) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (Text[] texts : pages) {
                PDPage page = new PDPage(A4);
                page.setRotation(rotate);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    for (Text t : texts) {
                        cs.beginText();
                        cs.setFont(PDType1Font.HELVETICA, 12);
                        cs.setTextMatrix(verticalInUserSpace
                                ? Matrix.getRotateInstance(Math.toRadians(90), t.x(), t.y())
                                : Matrix.getTranslateInstance(t.x(), t.y()));
                        cs.showText(t.text());
                        cs.endText();
                    }
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void coMoc_khungNgayDuoiMoc_rongDung200Cao56() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("NGUOI LAP BIEU", 100, 300)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "nguoi lap bieu");

        assertThat(p.page()).isEqualTo(1);
        assertThat(p.x2() - p.x1()).isEqualTo(200);
        assertThat(p.y2() - p.y1()).isEqualTo(56);
        // đỉnh khung cách đường chân chữ 4pt phía dưới (gốc dưới-trái ⇒ y nhỏ hơn 300)
        assertThat(p.y2()).isEqualTo(296);
        assertThat(p.y1()).isEqualTo(240);
        // chữ rộng ~85pt từ x=100 ⇒ tâm ~142 ⇒ x1 ≈ 42
        assertThat(p.x1()).isBetween(30, 55);
    }

    @Test
    void khongPhanBietHoaThuong_vaLayLanXuatHienCuoi() throws IOException {
        byte[] pdf = pdf(0, false,
                new Text[] {new Text("Thu kho", 100, 700), new Text("THU KHO", 300, 200)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "thu kho");

        // lần cuối theo thứ tự đọc = dòng thấp hơn (y=200)
        assertThat(p.y2()).isEqualTo(196);
    }

    @Test
    void tenBuocVietHoa_uuTienTieuDeKhungDungHoaThuong_khongBiTenNguoiPhiaDuoiCuopMoc() throws IOException {
        // BBKTDK 02/11: tiêu đề khung THU KHO (x=60) cùng dòng với khung khác; họ tên "Demo - Thu kho Phuc Ly" in dưới khung
        // ở cột bên phải — trước đây là lần xuất hiện cuối (không phân biệt hoa thường) nên dấu rơi sang cột đó.
        byte[] pdf = pdf(0, false, new Text[] {new Text("THU KHO", 60, 300), new Text("TRUONG DIEM KHO", 400, 300),
                new Text("Demo - Thu kho Phuc Ly", 380, 200)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "THU KHO");

        assertThat(p.y2()).isEqualTo(296);
        assertThat(p.x1()).isZero(); // tâm chữ ~85 ⇒ khung kẹp về mép trái, không phải cột x≈380
    }

    @Test
    void chuInHoaTrungTenBuocOTrangTruoc_khongKeoKhungKyKhoiTrangCuoi() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("THU KHO", 100, 700)},
                new Text[] {new Text("Thu kho", 300, 200)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "THU KHO");

        assertThat(p.page()).isEqualTo(2);
        assertThat(p.y2()).isEqualTo(196);
    }

    @Test
    void tenBuocVietHoa_khongCoBanDungHoaThuong_vanKhopNhuCachCu() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("Thu kho", 300, 200)});

        assertThat(SimSignPdf.locate(pdf, "THU KHO").y2()).isEqualTo(196);
    }

    @Test
    void tenBuocVietThuong_khopKhungInHoaNhuCachCu() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("TRUONG DIEM KHO", 300, 250)});

        assertThat(SimSignPdf.locate(pdf, "Truong diem kho").y2()).isEqualTo(246);
    }

    @Test
    void bacMau_chiTenVietHoaMoiCoBacDungHoaThuong() {
        assertThat(SimSignPdf.patterns("THỦ KHO")).hasSize(2);
        assertThat(SimSignPdf.patterns("TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO")).hasSize(2);
        assertThat(SimSignPdf.patterns("Thủ kho")).hasSize(1);
        assertThat(SimSignPdf.patterns("123")).hasSize(1);
    }

    @Test
    void mocOTrangCuoiCoMoc_khongPhaiTrangCuoiTaiLieu_thiDungTrangCoMoc() throws IOException {
        byte[] pdf = pdf(0, false,
                new Text[] {new Text("Thu kho", 100, 300)}, new Text[] {new Text("Trang hai khong co moc", 50, 50)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "Thu kho");

        assertThat(p.page()).isEqualTo(1);
        assertThat(p.y2()).isEqualTo(296);
    }

    @Test
    void khongThayMoc_gocDuoiPhaiTrangCuoi() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("trang 1", 50, 50)}, new Text[] {new Text("trang 2", 50, 50)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "Khong co chu nay");

        assertThat(p).isEqualTo(new SimSignPdf.Placement(2, 371, 24, 571, 80));
    }

    @Test
    void khongCoTenBuoc_cungVeGocDuoiPhai() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("x", 50, 50)});

        assertThat(SimSignPdf.locate(pdf, null)).isEqualTo(new SimSignPdf.Placement(1, 371, 24, 571, 80));
        assertThat(SimSignPdf.locate(pdf, "  ")).isEqualTo(new SimSignPdf.Placement(1, 371, 24, 571, 80));
    }

    @Test
    void trangXoay90_khongMoc_toaDoQuyVeHeGocCuaTrang() throws IOException {
        byte[] pdf = pdf(90, false, new Text[] {new Text("x", 50, 50)});

        // A4 = 595.28×841.89 pt. Hiển thị 841.89×595.28: khung (617.89,24)-(817.89,80) ⇒ hệ gốc: x = 595.28 - dy, y = dx
        assertThat(SimSignPdf.locate(pdf, "khong co")).isEqualTo(new SimSignPdf.Placement(1, 515, 617, 571, 817));
    }

    @Test
    void trangXoay90_coMoc_khungNamDuoiMocTheoHuongNguoiDocThay() throws IOException {
        // Chữ chạy từ dưới lên trong hệ gốc ⇒ người đọc thấy nằm ngang (trang xoay 90° kiểu Jasper khổ ngang).
        byte[] pdf = pdf(90, true, new Text[] {new Text("NGUOI KY", 300, 100)});

        SimSignPdf.Placement p = SimSignPdf.locate(pdf, "nguoi ky");

        // hiển thị: chữ bắt đầu dx=100, đường chân chữ cao 595.28-300=295.28 ⇒ khung đỉnh ở 291.28 ⇒ hệ gốc x = 595.28-291.28 = 304
        assertThat(p.x2()).isBetween(359, 361);
        assertThat(p.x1()).isBetween(303, 305);
        assertThat(p.y2() - p.y1()).isBetween(199, 201);
        assertThat(p.y1()).isBetween(20, 60);
    }

    @Test
    void magicBytes_vaChuKy() throws IOException {
        byte[] pdf = pdf(0, false, new Text[] {new Text("x", 50, 50)});
        assertThat(SimSignPdf.isPdf(pdf)).isTrue();
        assertThat(SimSignPdf.isPdf("<html>".getBytes())).isFalse();
        assertThat(SimSignPdf.isPdf(null)).isFalse();
        assertThat(SimSignPdf.hasSignature(pdf)).isFalse();
        // chuỗi /ByteRange trần không phải chữ ký
        assertThat(SimSignPdf.hasSignature("%PDF-1.7 ... /ByteRange [0 10 20 30] ...".getBytes())).isFalse();
        assertThat(SimSignPdf.endsWithSignature(pdf)).isFalse();
    }

    @Test
    void chuKyThat_phuToiHetTep_vaKyNoiTiepHaiLan() throws IOException {
        byte[] once = SignedPdfs.sign(pdf(0, false, new Text[] {new Text("x", 50, 50)}));
        byte[] twice = SignedPdfs.sign(once);

        assertThat(SimSignPdf.hasSignature(once)).isTrue();
        assertThat(SimSignPdf.endsWithSignature(once)).isTrue();
        assertThat(SimSignPdf.endsWithSignature(twice)).isTrue();
        // khoảng trắng ở đuôi không phải nội dung nối thêm
        assertThat(SimSignPdf.endsWithSignature(append(once, "\n\r\n "))).isTrue();
    }

    @Test
    void chuKyThat_nhungNoiThemSauKhiKy_khongPhuHetTep() throws IOException {
        byte[] once = SignedPdfs.sign(pdf(0, false, new Text[] {new Text("x", 50, 50)}));
        byte[] tampered = SignedPdfs.appendAfterSignature(once);

        assertThat(SimSignPdf.hasSignature(tampered)).isTrue();
        assertThat(SimSignPdf.endsWithSignature(tampered)).isFalse();
        assertThat(SimSignPdf.endsWithSignature(append(once, "x"))).isFalse();
    }

    @Test
    void pdfHongHoacNull_khongCoChuKy() {
        assertThat(SimSignPdf.hasSignature(null)).isFalse();
        assertThat(SimSignPdf.endsWithSignature("%PDF-1.4 rac".getBytes())).isFalse();
    }

    private static byte[] append(byte[] base, String tail) {
        byte[] t = tail.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] out = java.util.Arrays.copyOf(base, base.length + t.length);
        System.arraycopy(t, 0, out, base.length, t.length);
        return out;
    }

    @Test
    void pdfHong_nemIOException() {
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class,
                () -> SimSignPdf.locate("%PDF-1.4 rac".getBytes(), "x"));
    }
}
