package com.fis.inventory.service.impl;

import com.fis.inventory.dto.LotCardDto;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Mã QR thẻ lô hàng (the-lo-hang.md §In thẻ; vòng 11 Q5: Vật tư — số lượng + QR chứa serial, thẻ không in serial). */
class LotCardQrRendererTest {

    private final LotCardQrRenderer renderer = new LotCardQrRenderer();

    @Test
    void foodCardContentHasLotSiteLocationGoodsQtyInTonnesAndFullDate() {
        String text = LotCardQrRenderer.content(food(), List.of("ignored"));
        assertThat(text).contains("Mã lô: A1/1/L1", "Điểm kho: Điểm kho Phúc Lý", "Ngăn/Lô: Ngăn A1/1 / Lô 1",
                "Mặt hàng: Gạo tẻ", "Số QĐ: QD-01", "Khối lượng: 150.5 (1000 kg)", "Ngày nhập đầy lô: 02/11/2026");
        assertThat(text).as("Lương thực không có serial").doesNotContain("Serial");
    }

    @Test
    void equipmentQrListsSerialsAndCutsWhenOverCapacity() {
        LotCardDto card = equipment();
        assertThat(LotCardQrRenderer.content(card, List.of("S-1", "S-2"))).contains("Số lượng: 2 Bộ", "Serial: S-1, S-2");
        List<String> many = IntStream.range(0, 400).mapToObj(i -> "SERIAL-NUMBER-" + i).toList();
        String cut = LotCardQrRenderer.content(card, many);
        assertThat(cut.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(LotCardQrRenderer.MAX_BYTES);
        assertThat(cut).containsPattern("… \\(\\+\\d+ serial\\)$");
    }

    @Test
    void rendersScannablePngDataUriEvenAtCapacity() throws Exception {
        LotCardDto card = equipment();
        List<String> many = IntStream.range(0, 400).mapToObj(i -> "SERIAL-NUMBER-" + i).toList();
        String uri = renderer.render(card, many);
        assertThat(uri).startsWith("data:image/png;base64,");
        assertThat(decode(uri)).isEqualTo(LotCardQrRenderer.content(card, many));
    }

    private static String decode(String uri) throws Exception {
        byte[] png = Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        RGBLuminanceSource source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)),
                Map.of(DecodeHintType.CHARACTER_SET, "UTF-8", DecodeHintType.PURE_BARCODE, Boolean.TRUE)).getText();
    }

    private static LotCardDto food() {
        return LotCardDto.builder().key("B-1").warehouseCode("A1/1/L1").siteName("Điểm kho Phúc Lý")
                .compartmentName("Ngăn A1/1").lotName("Lô 1").goodsName("Gạo tẻ").decisionNo("QD-01")
                .qty(new BigDecimal("150.500")).endDate(LocalDate.of(2026, 11, 2)).build();
    }

    private static LotCardDto equipment() {
        return LotCardDto.builder().key("V-6-501-30").equipment(true).warehouseCode("B1/1/L2").siteName("Điểm kho Đông Anh")
                .compartmentName("Ngăn B1/1").lotName("Lô 2").goodsName("Nhà bạt").decisionNo("QD-VT")
                .qty(new BigDecimal("2")).uom("Bộ").endDate(LocalDate.of(2026, 10, 31)).build();
    }
}
