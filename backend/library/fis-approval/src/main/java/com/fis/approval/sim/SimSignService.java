package com.fis.approval.sim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fis.approval.store.SignatureStore;
import com.fis.core.util.CoreUtils;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Hai API BE đối tác của ĐT §8: cấp tài liệu cần ký ({@link #document}) và lưu bản đã ký ({@link #save}) — dùng chung
 * cho 3 luồng; phần riêng của từng luồng là {@link SimSignFlow}.
 *
 * <p>KHÔNG {@code @Transactional}: các bước mạng/ghi file nằm NGOÀI transaction DB, chỉ {@link SimSignFlow#complete} mở
 * transaction + khoá dòng (ĐT §8.2). Không bao giờ nhận PDF do trình duyệt tải lên: bản đã ký luôn do chính service
 * tải từ sign-service bằng token của người dùng. Không log token, PIN, {@code pdfBase64}, nội dung tệp.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SimSignService {

    private static final Pattern UUID_FORM = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern DOC_CODE = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    /**
     * Giao dịch đã hoàn tất quá lâu không được dùng để ký bước này: chặn cầm giao dịch CŨ (vòng duyệt trước, sau Từ chối)
     * đắp lên văn bản đã đổi nội dung. Giao dịch ký sống tối đa 5 phút (ĐT §6.4) và FE lưu ngay khi COMPLETED.
     */
    static final Duration MAX_TRANSACTION_AGE = Duration.ofMinutes(30);

    private final SimSignEndpoint endpoint;
    private final SimSignClient client;
    private final SimSignFiles files;
    private final SignatureStore signatureStore;

    public SimSignConfig config() {
        return new SimSignConfig(endpoint.enabled(), endpoint.pinOnWeb(), endpoint.sourceSystem());
    }

    /** ĐT §8.1. Quyền + trạng thái do {@link SimSignFlow#prepare} kiểm (403 / 409). */
    public SimSignDocument document(SimSignFlow flow, Long id) {
        endpoint.requireEnabled();
        SimSignContext ctx = flow.prepare(id);
        byte[] pdf = SimSignSource.pdf(files, ctx);
        SimSignPdf.Placement p = placement(pdf, ctx);
        return new SimSignDocument(SimSignSource.fileName(ctx), Base64.getEncoder().encodeToString(pdf),
                new SimSignDocument.ViTri(p.page(), p.x1(), p.y1(), p.x2(), p.y2()), endpoint.sourceSystem(),
                ctx.sourceRef(), SimSignSource.reason(ctx), SimSignSource.description(ctx), SimSignPdf.hasSignature(pdf));
    }

    /** ĐT §8.2 — đúng thứ tự: (a) mã đã lưu, (b) GET giao dịch, (c) tải + kiểm PDF, (d) ghi object mới, (e) hoàn thành bước. */
    public SimSignSaved save(SimSignFlow flow, Long id, String maGiaoDich) {
        endpoint.requireEnabled();
        if (maGiaoDich == null || !UUID_FORM.matcher(maGiaoDich).matches()) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_INVALID_TRANSACTION", "approval.sim.invalidTransaction");
        }
        SimSignSaved prior = replay(flow, id, maGiaoDich);
        if (prior != null) {
            return prior;
        }
        SimSignContext ctx = flow.prepare(id);
        JsonNode tx = client.getTransaction(maGiaoDich);
        verify(tx, ctx);
        String docCode = tx.path("documents").path(0).path("docCode").asText("");
        if (!DOC_CODE.matcher(docCode).matches()) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_BAD_DOCUMENT", "approval.sim.badDocument");
        }
        byte[] signed = client.downloadSigned(maGiaoDich, docCode);
        if (!SimSignPdf.isPdf(signed) || !SimSignPdf.endsWithSignature(signed)) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_SIGNED", "approval.sim.notSigned");
        }
        // R-H1: bản đã ký phải là bản NỐI TIẾP của đúng file hệ thống đang giữ (PAdES incremental update). Đọc ngoài khoá
        // dòng; sourceRef có phiên bản file + kiểm lại dưới khoá (complete) bảo đảm CURRENT_FILE_KEY không đổi giữa chừng.
        if (!SimSignSource.startsWith(signed, SimSignSource.pdf(files, ctx))) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_DOCUMENT_MISMATCH", "approval.sim.documentMismatch");
        }
        String newKey = files.writeNew(ctx.ownerTable(), ctx.ownerId(), signed);
        try {
            SimSignSaved saved = flow.complete(id, ctx.sourceRef(), newKey, maGiaoDich, serialOf(tx));
            if (!newKey.equals(saved.fileKey())) {
                files.deleteQuietly(newKey);
            }
            log.info("Đã ký SIM {} bước {} — giao dịch {} bởi {}", ctx.ownerTable() + ":" + ctx.ownerId(), ctx.stepKey(),
                    maGiaoDich, CoreUtils.getUsername());
            return saved;
        } catch (RuntimeException e) {
            files.deleteQuietly(newKey);
            throw e;
        }
    }

    /** (a) {@code EXT_REF} đã có: cùng văn bản + đúng người ký ⇒ trả kết quả cũ; khác văn bản ⇒ 409. Chưa có ⇒ null. */
    private SimSignSaved replay(SimSignFlow flow, Long id, String maGiaoDich) {
        List<SignatureStore.ExtRefOwner> owners = signatureStore.ownersOfExtRef(maGiaoDich);
        if (owners.isEmpty()) {
            return null;
        }
        if (!owners.contains(new SignatureStore.ExtRefOwner(flow.ownerTable(), id))) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_TRANSACTION_USED", "approval.sim.transactionUsed");
        }
        // Xem được văn bản (404 nếu không) VÀ là người đã ký lần lưu đó — như lần lưu đầu đòi đúng người ký (403 chung chung).
        SimSignSaved prior = flow.current(id, maGiaoDich);
        if (!signatureStore.extRefSignedBy(flow.ownerTable(), id, maGiaoDich, CoreUtils.getUsername())) {
            throw new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "approval.sim.notAssignee");
        }
        return prior;
    }

    /** (b) giao dịch phải đúng phân hệ, đúng văn bản + bước, và đã COMPLETED. */
    private void verify(JsonNode tx, SimSignContext ctx) {
        if (!endpoint.sourceSystem().equals(tx.path("sourceSystem").asText())
                || !ctx.sourceRef().equals(tx.path("sourceRef").asText())) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_SOURCE_MISMATCH", "approval.sim.sourceMismatch");
        }
        if (!"COMPLETED".equals(tx.path("status").asText())) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_COMPLETED", "approval.sim.notCompleted");
        }
        Instant finished = instantOf(tx.path("finishedAt"), tx.path("createdAt"));
        if (finished != null && finished.isBefore(Instant.now().minus(MAX_TRANSACTION_AGE))) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_TRANSACTION_STALE", "approval.sim.transactionStale");
        }
        if (tx.path("documents").size() != 1) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_BAD_DOCUMENT", "approval.sim.badDocument");
        }
    }

    /** Mốc thời gian ISO-8601 UTC (ĐT §6.1) của giao dịch: {@code finishedAt}, thiếu thì {@code createdAt}; không đọc được ⇒ null. */
    private static Instant instantOf(JsonNode finishedAt, JsonNode createdAt) {
        JsonNode node = finishedAt.isTextual() ? finishedAt : createdAt;
        try {
            return node.isTextual() ? Instant.parse(node.asText()) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String serialOf(JsonNode tx) {
        String serial = tx.path("certSerial").asText(null);
        if (serial == null || serial.isBlank()) {
            return null;
        }
        return serial.length() > 255 ? serial.substring(0, 255) : serial;
    }

    private static SimSignPdf.Placement placement(byte[] pdf, SimSignContext ctx) {
        try {
            return SimSignPdf.locate(pdf, ctx.stepName());
        } catch (IOException | RuntimeException e) {
            log.warn("Không đọc được PDF của {} để đặt khung ký: {}", ctx.sourceRef(), e.getClass().getSimpleName());
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_PDF", "approval.sim.notPdf");
        }
    }

}
