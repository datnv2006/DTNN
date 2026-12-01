package com.fis.report.service.execution;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.exception.UnauthorizedException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.PageableUtils;
import com.fis.report.dto.ReportExportHistoryDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportExportHistory;
import com.fis.report.model.ExportFormat;
import com.fis.report.model.request.ReportExportHistoryFilterRequest;
import com.fis.report.repository.ReportExportHistoryRepository;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.specification.ReportExportHistorySpecification;
import com.fis.report.utils.SearchPageUtils;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Xuất báo cáo OFFLINE: đưa yêu cầu vào hàng đợi REPORT_EXPORT_HISTORY, scheduler xử lý nền
 * (thực thi Jasper + lưu file qua ReportFileStorage), cập nhật trạng thái. Cung cấp tra cứu + tải file.
 */
@Slf4j
@Service
public class ReportOfflineService {

    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() { }.getType();

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "requestedDatetime");

    /** Trần độ dài ghi chú, khớp REPORT_EXPORT_HISTORY.NOTE VARCHAR2(500). */
    private static final int NOTE_MAX_LENGTH = 500;

    private final ReportExportHistoryRepository historyRepository;
    private final ReportExecutionService executionService;
    private final OfflineJobService jobService;
    private final ReportFileStorage fileStorage;
    private final ThreadPoolTaskExecutor offlineExecutor;
    private final FunctionPermissionService permissionService;
    private final MessageHelper messageHelper;
    private final Gson gson = new Gson();

    /** Số job lấy mỗi lượt poll (đẩy sang executor xử lý song song). */
    @Value("${report.offline.claim-batch-size:50}")
    private int claimBatchSize;

    /** Thời hạn lease mỗi lần đặt/gia hạn (ms). Node xử lý gia hạn định kỳ; hết hạn = node chết → job được reclaim. */
    @Value("${report.offline.lease-ms:120000}")
    private long leaseMs;

    /**
     * Công tắc tắt toàn bộ việc chạy nền.
     *
     * <p>Phải kiểm TRONG phương thức, không thể dùng {@code @ConditionalOnProperty} trên một
     * {@code @Configuration} mang {@code @EnableScheduling} như bản gốc: {@code fis-core}
     * {@code CoreConfig} đã bật {@code @EnableScheduling} vô điều kiện cho mọi service, nên mọi
     * {@code @Scheduled} vẫn đăng ký dù bean cấu hình kia không được tạo.</p>
     */
    @Value("${schedule.enabled:true}")
    private boolean scheduleEnabled;

    /** Tập job node này ĐANG xử lý — dùng để gia hạn lease (heartbeat) theo lô. */
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public ReportOfflineService(ReportExportHistoryRepository historyRepository,
                                ReportExecutionService executionService,
                                OfflineJobService jobService,
                                ReportFileStorage fileStorage,
                                @Qualifier("reportOfflineExecutor") ThreadPoolTaskExecutor offlineExecutor,
                                FunctionPermissionService permissionService,
                                MessageHelper messageHelper) {
        this.historyRepository = historyRepository;
        this.executionService = executionService;
        this.jobService = jobService;
        this.fileStorage = fileStorage;
        this.offlineExecutor = offlineExecutor;
        this.permissionService = permissionService;
        this.messageHelper = messageHelper;
    }

    /** Đưa yêu cầu xuất offline vào hàng đợi, trả bản ghi lịch sử (status = chờ xử lý). */
    @Transactional
    public ReportExportHistoryDto enqueue(String code, ExportFormat format, Map<String, Object> params, String note) {
        ReportConfig report = executionService.getActiveReportByCode(code);
        if (report.getExportOffline() == null || report.getExportOffline() != 1) {
            throw new ValidationException(messageHelper.getMessage("reportExport.validation.offlineNotAllowed"));
        }
        ReportExportHistory h = ReportExportHistory.builder()
                .reportConfigId(report.getReportConfigId())
                .reportCode(report.getCode())
                .reportName(report.getName())
                .docType(format.ext())
                .note(note != null && note.length() > NOTE_MAX_LENGTH
                        ? note.substring(0, NOTE_MAX_LENGTH) : note)
                .params(gson.toJson(params == null ? Map.of() : params))
                .status(ReportExportHistory.STATUS_PENDING)
                .userName(CoreUtils.getUsername())
                .requestedDatetime(LocalDateTime.now(ZoneId.systemDefault()))
                .build();
        return toDto(historyRepository.save(h));
    }

    /**
     * Scheduler: lấy 1 lô job đang chờ rồi ĐẨY sang executor xử lý SONG SONG.
     * Poll ngắn, không tự render → không chiếm luồng scheduler; render chạy trên executor, ngoài transaction.
     */
    @Scheduled(fixedDelayString = "${schedule.offline-dispatch-delay-ms:5000}")
    public void processPending() {
        if (!scheduleEnabled) {
            return;
        }
        // Trả job có lease hết hạn (node xử lý đã chết) về PENDING trước khi lấy lô mới.
        int reclaimed = jobService.reclaimExpired();
        if (reclaimed > 0) {
            log.warn("Reclaim {} job xuất offline có lease hết hạn (node chết) → PENDING", reclaimed);
        }
        for (ReportExportHistory job : jobService.findPending(claimBatchSize)) {
            // Chụp dữ liệu bất biến của job trước khi entity detached (rời tx readOnly).
            Long id = job.getReportExportHistoryId();
            String code = job.getReportCode();
            String docType = job.getDocType();
            String paramsJson = job.getParams();
            offlineExecutor.execute(() -> runJob(id, code, docType, paramsJson));
        }
    }

    /**
     * Xử lý 1 job trên luồng executor: claim ATOMIC (chống double-processing), render + lưu file NGOÀI transaction,
     * cuối cùng cập nhật trạng thái bằng transaction ngắn. Semaphore trong ReportExecutionService chặn RAM.
     */
    void runJob(Long id, String code, String docType, String paramsJson) {
        if (!jobService.claim(id, leaseMs)) {
            return; // luồng/node khác đã giành job này
        }
        inFlight.add(id); // để heartbeat gia hạn lease trong lúc render
        Path tmp = null;
        try {
            ExportFormat fmt = ExportFormat.fromString(docType);
            if (fmt == null) {
                fmt = ExportFormat.PDF;
            }
            Map<String, Object> params = gson.fromJson(paramsJson == null ? "{}" : paramsJson, MAP_TYPE);
            tmp = createPrivateTempFile("." + fmt.ext());
            ReportExecutionService.ExportMeta meta;
            try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                meta = executionService.exportToStream(code, params, fmt, os);
            }
            long size = Files.size(tmp);
            // Khoá tương đối; kho lưu trữ ghép thêm base-path và trả về khoá ĐẦY ĐỦ — phải lưu
            // khoá đầy đủ xuống DB, không thì lúc tải file lại 404 (xem TemplateStorageService#save).
            String relativeKey = "export/" + LocalDate.now(ZoneId.systemDefault()) + "/" + UUID.randomUUID() + "." + fmt.ext();
            String objectKey;
            try (InputStream in = new BufferedInputStream(Files.newInputStream(tmp))) {
                objectKey = fileStorage.put(relativeKey, in, size, meta.mimeType());
            }
            jobService.markDone(id, objectKey, meta.fileName(), size);
        } catch (Exception e) {
            log.warn("Xuất offline job {} lỗi: {}", id, e.getMessage());
            jobService.markError(id, e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            inFlight.remove(id);
            deleteQuietly(tmp);
        }
    }

    /**
     * Tạo file tạm chỉ chủ sở hữu đọc/ghi được. POSIX: quyền rw-------. Hệ không POSIX (Windows
     * máy dev): đặt trong thư mục riêng dưới home của user chạy service, không dùng thư mục tạm chung.
     */
    private static Path createPrivateTempFile(String suffix) throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return Files.createTempFile("rpt-offline-", suffix,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        Path dir = Files.createDirectories(Path.of(System.getProperty("user.home"), ".dtnn", "report-offline-tmp"));
        return Files.createTempFile(dir, "rpt-offline-", suffix);
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.debug("Chưa xoá được file tạm {}: {}", file, e.getMessage());
            file.toFile().deleteOnExit();
        }
    }

    /** Heartbeat: gia hạn lease cho toàn bộ job node này đang xử lý (1 UPDATE gom). */
    @Scheduled(fixedDelayString = "${report.offline.heartbeat-ms:30000}")
    public void heartbeat() {
        if (!scheduleEnabled || inFlight.isEmpty()) {
            return;
        }
        jobService.extendLease(List.copyOf(inFlight), leaseMs);
    }

    @Transactional(readOnly = true)
    public PageableResponse<ReportExportHistoryDto> search(SearchRequest<ReportExportHistoryFilterRequest> request) {
        ReportExportHistoryFilterRequest f = request.getFilter() != null
                ? request.getFilter() : new ReportExportHistoryFilterRequest();
        Specification<ReportExportHistory> spec = Specification.allOf(
                // Chỉ trả lịch sử của chính người dùng hiện tại (chống xem lịch sử người khác).
                ReportExportHistorySpecification.hasUserName(CoreUtils.getUsername()),
                ReportExportHistorySpecification.hasReportCode(f.getReportCode()),
                ReportExportHistorySpecification.hasReportName(f.getReportName()),
                ReportExportHistorySpecification.hasNote(f.getNote()),
                ReportExportHistorySpecification.hasStatus(f.getStatus()),
                ReportExportHistorySpecification.hasReportConfigId(f.getReportConfigId()));
        Page<ReportExportHistory> page =
                historyRepository.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        return PageableUtils.toPageableResponseWithItemMapper(page, this::toDto);
    }

    /** Mở STREAM đọc file đã xuất (không nạp cả file vào RAM) để tải xuống. Bên gọi tự đóng stream. */
    @Transactional(readOnly = true)
    public DownloadResult download(Long id) {
        ReportExportHistory job = historyRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        messageHelper.getMessage("reportExportHistory.notFound", id)));
        // Chống IDOR: chỉ chủ sở hữu, hoặc người có quyền chức năng của báo cáo đó, được tải file.
        String currentUser = CoreUtils.getUsername();
        if (!java.util.Objects.equals(currentUser, job.getUserName())
                && !permissionService.canAccess(job.getReportCode())) {
            // Ngữ nghĩa là 403; GlobalExceptionHandler của fis-core chỉ map 401 — xem
            // FunctionPermissionService#require để biết lý do dùng UnauthorizedException.
            throw new UnauthorizedException(messageHelper.getMessage("reportExportHistory.download.forbidden"));
        }
        boolean ready = job.getStatus() != null
                && job.getStatus() == ReportExportHistory.STATUS_DONE
                && job.getObjectKey() != null;
        if (!ready) {
            throw new ValidationException(messageHelper.getMessage("reportExportHistory.download.notReady"));
        }
        InputStream stream = fileStorage.openStream(job.getObjectKey());
        ExportFormat fmt = ExportFormat.fromString(job.getDocType());
        String mime = fmt != null ? fmt.mimeType() : "application/octet-stream";
        return new DownloadResult(stream, mime, job.getFileName(), job.getFileSize());
    }

    private ReportExportHistoryDto toDto(ReportExportHistory h) {
        return ReportExportHistoryDto.builder()
                .reportExportHistoryId(h.getReportExportHistoryId()).reportConfigId(h.getReportConfigId())
                .reportCode(h.getReportCode()).reportName(h.getReportName())
                .docType(h.getDocType()).note(h.getNote()).status(h.getStatus())
                .objectKey(h.getObjectKey()).fileName(h.getFileName()).fileSize(h.getFileSize())
                .errorMessage(h.getErrorMessage()).userName(h.getUserName())
                .requestedDatetime(h.getRequestedDatetime()).finishedDatetime(h.getFinishedDatetime())
                .build();
    }

    public record DownloadResult(InputStream stream, String mimeType, String fileName, Long size) {
    }
}
