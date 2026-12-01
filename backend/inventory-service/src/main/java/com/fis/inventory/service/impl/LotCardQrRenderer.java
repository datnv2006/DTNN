package com.fis.inventory.service.impl;

import com.fis.inventory.dto.LotCardDto;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Mã QR ở chân thẻ lô hàng (the-lo-hang.md §In thẻ): định danh lô + điểm kho + ngăn/lô + mặt hàng + số lượng + ngày nhập đầy lô;
 * Vật tư thêm danh sách serial của lô (thẻ không in từng serial — vòng 11 Q5). Nội dung là văn bản UTF-8.
 *
 * <p>QR mức sửa lỗi M chứa tối đa ~2.300 byte: lô quá nhiều serial thì cắt danh sách và ghi "… (+N serial)" để mã vẫn quét
 * được — số serial đầy đủ vẫn ở dòng Số lượng.</p>
 */
@Slf4j
@Component
public class LotCardQrRenderer {

    static final int MAX_BYTES = 2_200;
    private static final int TAIL_RESERVE = 32;
    private static final int SIZE = 220;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Ảnh PNG dạng data URI; lỗi sinh ảnh ⇒ {@code null} (thẻ vẫn in, không có QR). */
    public String render(LotCardDto card, List<String> serials) {
        String text = content(card, serials);
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, SIZE, SIZE, hints);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png(matrix));
        } catch (WriterException | IOException | IllegalArgumentException e) {
            log.warn("Không sinh được mã QR thẻ lô hàng {}: {}", card.getKey(), e.getMessage());
            return null;
        }
    }

    /** Nội dung mã QR — tách riêng để kiểm thử. */
    static String content(LotCardDto card, List<String> serials) {
        StringBuilder text = new StringBuilder("THẺ LÔ HÀNG\n");
        line(text, "Mã lô", card.getWarehouseCode());
        line(text, "Điểm kho", card.getSiteName());
        line(text, "Ngăn/Lô", location(card));
        line(text, "Mặt hàng", card.getGoodsName());
        line(text, "Số QĐ", card.getDecisionNo());
        if (card.isEquipment()) {
            line(text, "Số lượng", join(qty(card.getQty()), card.getUom()));
        } else {
            line(text, "Khối lượng", join(qty(card.getQty()), "(1000 kg)"));
        }
        line(text, "Ngày nhập đầy lô", card.getEndDate() == null ? null : DATE.format(card.getEndDate()));
        if (card.isEquipment() && serials != null && !serials.isEmpty()) {
            appendSerials(text, serials);
        }
        return text.toString().stripTrailing();
    }

    private static void appendSerials(StringBuilder text, List<String> serials) {
        text.append("Serial: ");
        for (int i = 0; i < serials.size(); i++) {
            String part = (i == 0 ? "" : ", ") + serials.get(i);
            // Chừa chỗ cho đuôi "… (+N serial)" để mã không vượt sức chứa khi phải cắt
            if (bytes(text) + bytes(part) + TAIL_RESERVE > MAX_BYTES) {
                text.append(" … (+").append(serials.size() - i).append(" serial)");
                return;
            }
            text.append(part);
        }
    }

    static String location(LotCardDto card) {
        String compartment = card.getCompartmentName();
        String lot = card.getLotName();
        if (compartment == null) {
            return lot;
        }
        return lot == null ? compartment : compartment + " / " + lot;
    }

    private static void line(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append(label).append(": ").append(value.trim()).append('\n');
        }
    }

    private static String join(String a, String b) {
        if (a == null) {
            return null;
        }
        return b == null || b.isBlank() ? a : a + " " + b;
    }

    private static String qty(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static int bytes(CharSequence value) {
        return value.toString().getBytes(StandardCharsets.UTF_8).length;
    }

    private static byte[] png(BitMatrix matrix) throws IOException {
        BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int x = 0; x < matrix.getWidth(); x++) {
            for (int y = 0; y < matrix.getHeight(); y++) {
                image.setRGB(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
