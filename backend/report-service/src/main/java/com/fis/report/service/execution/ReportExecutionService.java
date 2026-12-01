package com.fis.report.service.execution;

import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import com.fis.report.entity.ReportApi;
import com.fis.report.entity.ReportConfig;
import com.fis.report.jasper.RefCursorCall;
import com.fis.report.jasper.RowTap;
import com.fis.report.entity.ReportParameter;
import com.fis.report.entity.ReportParameterConfig;
import com.fis.report.entity.ReportTemplate;
import com.fis.report.model.ExportFormat;
import com.fis.report.repository.ReportApiRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportParameterConfigRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.repository.ReportTemplateRepository;
import com.fis.report.utils.ReportDateParamParser;
import com.fis.report.utils.ReportParameterRules;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRQuery;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.export.HtmlExporter;
import net.sf.jasperreports.engine.export.JRCsvExporter;
import net.sf.jasperreports.engine.export.ooxml.JRDocxExporter;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.engine.fill.JRSwapFileVirtualizer;
import net.sf.jasperreports.engine.util.JRSwapFile;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleHtmlExporterOutput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleWriterExporterOutput;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.mvel2.MVEL;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import com.fis.core.util.CoreUtils;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Engine thực thi báo cáo: chọn template (biến thể theo MVEL), compile JRXML (có cache), fill bằng
 * pool kết nối động, và xuất ra PDF/XLSX/DOCX/CSV/HTML. Dùng chung cho viewer (N-S) và API dịch vụ (E-W).
 */
@Slf4j
@Service
public class ReportExecutionService {

    /**
     * Tham số dựng sẵn của mẫu Lập báo cáo 2 bước: mẫu khai {@code <parameter name="FIS_REPORT_INSTANCE_ID"
     * class="java.lang.Long" forPrompting="false"/>} thì lúc lập, bước 1 chạy query lấy số liệu chi tiết (ngăn/lô)
     * chép vào {@code REPORT_INSTANCE_ATTR}, bước 2 fill lại với tham số này = id bản để mẫu tổng hợp TỪ số liệu đã lưu.
     */
    public static final String INSTANCE_PARAM = "FIS_REPORT_INSTANCE_ID";

    /** Tham số dựng sẵn: mã bản báo cáo (vd ô "Số:" của biểu) — mẫu khai {@code forPrompting="false"} để in. */
    public static final String REPORT_CODE_PARAM = "FIS_REPORT_CODE";

    /**
     * Tham số dựng sẵn: cấp đơn vị thấp nhất được lập ({@code REPORT_CONFIG.LOWEST_ORG_LEVEL}) — mọi lượt chạy (Lập 2
     * lượt, Xem, Xuất) đều có, thủ tục dùng để chọn nguồn: cấp thấp nhất ⇒ bảng nghiệp vụ theo ngăn/lô, cấp trên ⇒ dòng
     * ngăn/lô từ bản Đã duyệt của cấp dưới.
     */
    public static final String LOWEST_LEVEL_PARAM = "FIS_LOWEST_LEVEL";

    /**
     * Tham số dựng sẵn: họ tên in ở khối NGƯỜI LẬP BIỂU — bản đã lưu là người lập, chưa lưu là người đang xem (spec 002
     * FR-044). Chỉ truyền khi mẫu khai tham số này ({@link #templateDeclares}) nên mẫu cũ không đổi.
     */
    public static final String CREATOR_NAME_PARAM = "FIS_CREATOR_NAME";

    /**
     * Tham số dựng sẵn: họ tên khối ký cuối (Trưởng điểm kho / Chi cục trưởng / Cục trưởng) — người ký bước cuối của luồng
     * ký theo nút kho lập bản (người được chọn ký thay, không có thì người giữ vai). Chỉ truyền khi mẫu khai tham số này.
     */
    public static final String HEAD_NAME_PARAM = "FIS_HEAD_NAME";

    /** Tham số dựng sẵn: họ tên khối ký giữa (Trưởng phòng KTBQ / Trưởng ban KHCN) — bước liền trước bước cuối. */
    public static final String CHECKER_NAME_PARAM = "FIS_CHECKER_NAME";

    /** Biến dựng sẵn cho nguồn dữ liệu của ô chọn (SQL {@code :currentUsername}, {@code :currentWarehouseId}). */
    static final String CURRENT_USERNAME = "currentUsername";
    static final String CURRENT_WAREHOUSE_ID = "currentWarehouseId";
    private static final String WAREHOUSE_CLAIM = "warehouseId";

    /** {@code REPORT_PARAMETER.PARAM_USAGE}: tham số chỉ dùng ở bộ lọc Tìm kiếm. */
    private static final String SEARCH_ONLY = "SEARCH";

    private final ReportConfigRepository configRepository;
    private final ReportParameterRepository parameterRepository;
    private final ReportTemplateRepository templateRepository;
    private final ReportParameterConfigRepository parameterConfigRepository;
    private final ReportApiRepository apiRepository;
    private final DynamicDataSourceManager dataSourceManager;
    private final ApiDataService apiDataService;
    private final TemplateStorageService templateStorage;
    private final MessageHelper messageHelper;

    /** Số template compile giữ trong cache (LRU) — chặn phình bộ nhớ khi có nhiều báo cáo/biến thể. */
    @Value("${report.execution.compiled-cache-size:100}")
    private int compiledCacheSize;

    /**
     * Cache JasperReport đã compile theo object key JRXML (tránh compile lại mỗi lần chạy).
     * LRU giới hạn kích thước; khởi tạo ở {@link #initSlots()} khi đã có {@code compiledCacheSize}.
     */
    private Map<String, JasperReport> compiledCache;

    // --- Tối ưu RAM (xem benchmark ExportBenchmark) ---
    @Value("${report.execution.virtualizer.enabled:true}")
    private boolean virtualizerEnabled;
    @Value("${report.execution.virtualizer.max-pages-in-memory:100}")
    private int virtualizerMaxPages;
    @Value("${report.execution.virtualizer.swap-dir:}")
    private String virtualizerSwapDir;
    @Value("${report.execution.max-concurrent:4}")
    private int maxConcurrent;
    @Value("${report.execution.acquire-timeout-ms:120000}")
    private long acquireTimeoutMs;

    /** Giới hạn số lần fill+export NẶNG chạy song song (chống RAM nhân theo số request). */
    private Semaphore exportSlots;

    @PostConstruct
    void initSlots() {
        exportSlots = new Semaphore(Math.max(1, maxConcurrent), true);
        final int max = Math.max(16, compiledCacheSize);
        compiledCache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, JasperReport> eldest) {
                return size() > max;
            }
        });
    }

    public ReportExecutionService(ReportConfigRepository configRepository,
                                  ReportParameterRepository parameterRepository,
                                  ReportTemplateRepository templateRepository,
                                  ReportParameterConfigRepository parameterConfigRepository,
                                  ReportApiRepository apiRepository,
                                  DynamicDataSourceManager dataSourceManager,
                                  ApiDataService apiDataService,
                                  TemplateStorageService templateStorage,
                                  MessageHelper messageHelper) {
        this.configRepository = configRepository;
        this.parameterRepository = parameterRepository;
        this.templateRepository = templateRepository;
        this.parameterConfigRepository = parameterConfigRepository;
        this.apiRepository = apiRepository;
        this.dataSourceManager = dataSourceManager;
        this.apiDataService = apiDataService;
        this.templateStorage = templateStorage;
        this.messageHelper = messageHelper;
    }

    /**
     * Nạp option động (refresh-by) cho 1 tham số dạng chọn: dựng input params từ REPORT_PARAMETER_CONFIG
     * (FIXED = giá trị cố định, PARAM = lấy giá trị tham số cha theo rp_param_id) rồi gọi nguồn API.
     */
    public List<Map<String, Object>> fetchParamOptions(String code, String paramCode, Map<String, Object> currentValues) {
        ReportConfig report = getActiveReportByCode(code);
        ReportParameter param = parameterRepository
                .findFirstByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(report.getReportConfigId(), paramCode, 1)
                .orElseThrow(() -> new NotFoundException(
                        messageHelper.getMessage("reportParameter.notFound", paramCode)));
        if (param.getReportApiId() == null) {
            return List.of();
        }
        ReportApi api = apiRepository.findById(param.getReportApiId())
                .orElseThrow(() -> new NotFoundException(
                        messageHelper.getMessage("reportApi.notFound", param.getReportApiId())));
        Map<String, Object> values = currentValues == null ? Map.of() : currentValues;
        Map<String, Object> inputParams = new HashMap<>();
        for (ReportParameterConfig cfg : parameterConfigRepository.findByReportParameterIdAndStatus(param.getReportParameterId(), 1)) {
            if (cfg.getType() != null && cfg.getType() == 0) {
                // PARAM: value = rp_param_id của tham số cha → lấy giá trị hiện tại theo hiddenName cha.
                Object v = null;
                try {
                    Long parentId = Long.valueOf(cfg.getValue());
                    ReportParameter parent = parameterRepository.findById(parentId).orElse(null);
                    if (parent != null) {
                        v = values.get(parent.getHiddenName());
                    }
                } catch (NumberFormatException ignored) {
                    v = values.get(cfg.getValue());
                }
                inputParams.put(cfg.getCode(), v);
            } else {
                inputParams.put(cfg.getCode(), cfg.getValue()); // FIXED
            }
        }
        // Biến dựng sẵn (không cần khai REPORT_PARAMETER_CONFIG): người dùng hiện tại và kho của họ (claim warehouseId),
        // vd nguồn Đơn vị chỉ hiện đơn vị của user + đơn vị con.
        inputParams.putIfAbsent(CURRENT_USERNAME, CoreUtils.getUsername());
        inputParams.putIfAbsent(CURRENT_WAREHOUSE_ID, currentWarehouseId());
        return apiDataService.fetchRows(api, inputParams);
    }

    /** Claim {@code warehouseId} của JWT đang xử lý (cùng nguồn với {@code /auth/me}); không có ⇒ null. */
    public static Long currentWarehouseId() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            Object v = jwt.getToken().getClaim(WAREHOUSE_CLAIM);
            if (v instanceof Number n) {
                return n.longValue();
            }
            if (v != null && String.valueOf(v).trim().matches("\\d+")) {
                return Long.valueOf(String.valueOf(v).trim());
            }
        }
        return null;
    }

    /** Mẫu đang dùng (theo tham số) có khai tham số {@code name} không — vd {@link #INSTANCE_PARAM}. */
    public boolean templateDeclares(String code, Map<String, Object> rawParams, String name) {
        ReportConfig report = getActiveReportByCode(code);
        Map<String, Object> jasperParams = convertParams(getParameters(report.getReportConfigId()),
                rawParams == null ? Map.of() : rawParams);
        String templateKey = chooseTemplateKey(report, jasperParams);
        if (templateKey == null || templateKey.isBlank()) {
            return false;
        }
        return Arrays.stream(compile(templateKey).getParameters()).anyMatch(p -> name.equals(p.getName()));
    }

    public ReportConfig getActiveReportByCode(String code) {
        return configRepository.findFirstByCodeIgnoreCaseAndStatus(code, 1)
                .orElseThrow(() -> new NotFoundException(
                        messageHelper.getMessage("reportConfig.notFoundByCode", code)));
    }

    public List<ReportParameter> getParameters(Long reportConfigId) {
        return parameterRepository.findByReportConfigIdAndStatusOrderByPositionXAscPositionYAsc(reportConfigId, 1);
    }

    /**
     * Thực thi + xuất báo cáo theo mã, GIỮ NGUYÊN kết quả trong bộ nhớ (byte[]).
     * Dùng cho xem online / file nhỏ. Với file lớn (offline) nên dùng {@link #exportToStream}.
     */
    public ExportResult export(String code, Map<String, Object> rawParams, ExportFormat format) {
        return export(code, rawParams, format, null);
    }

    /**
     * Như {@link #export(String, Map, ExportFormat)}, kèm {@code rowTap} nhận từng dòng dataset chính TRONG LÚC
     * fill — Lập báo cáo chép số liệu bản ({@code REPORT_INSTANCE_ATTR}) mà query chỉ chạy một lần.
     * Luôn fill bằng Jasper (bỏ qua chế độ xuất dữ liệu) để có đủ dòng cho {@code rowTap}.
     */
    public ExportResult export(String code, Map<String, Object> rawParams, ExportFormat format, RowTap.Handler rowTap) {
        return export(code, rawParams, format, rowTap, Map.of());
    }

    /** Như {@link #export(String, Map, ExportFormat, RowTap.Handler)}, kèm tham số dựng sẵn {@code builtIns}. */
    public ExportResult export(String code, Map<String, Object> rawParams, ExportFormat format, RowTap.Handler rowTap,
                               Map<String, Object> builtIns) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ExportMeta meta = doExport(code, rawParams, format, baos, rowTap, builtIns, null);
        return new ExportResult(baos.toByteArray(), meta.mimeType(), meta.fileName());
    }

    /**
     * Fill trên {@code connection} cho sẵn (không lấy từ pool của nguồn, không đóng nó), kèm tham số dựng sẵn
     * {@code builtIns}. Dùng cho bước 2 của Lập báo cáo: đọc {@code REPORT_INSTANCE_ATTR} vừa ghi trong CÙNG
     * transaction — kết nối khác chưa thấy các dòng đó.
     */
    public ExportResult export(String code, Map<String, Object> rawParams, ExportFormat format,
                               Map<String, Object> builtIns, Connection connection) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ExportMeta meta = doExport(code, rawParams, format, baos, null, builtIns, connection);
        return new ExportResult(baos.toByteArray(), meta.mimeType(), meta.fileName());
    }

    /**
     * Thực thi + xuất báo cáo GHI THẲNG ra {@code out} (không dựng byte[] toàn bộ trong RAM).
     * Dùng cho xuất offline/file lớn: bên gọi truyền OutputStream tới file tạm / storage.
     * Bên gọi tự đóng {@code out}.
     */
    public ExportMeta exportToStream(String code, Map<String, Object> rawParams, ExportFormat format, OutputStream out) {
        return doExport(code, rawParams, format, out, null, Map.of(), null);
    }

    private ExportMeta doExport(String code, Map<String, Object> rawParams, ExportFormat format, OutputStream out,
                                RowTap.Handler rowTap, Map<String, Object> builtIns, Connection connection) {
        ReportConfig report = getActiveReportByCode(code);
        if (report.getReportConnectionId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportExecution.connection.missing"));
        }
        Map<String, Object> jasperParams = exportParams(report, rawParams, builtIns);
        JasperReport compiled = compile(requireTemplateKey(report, jasperParams));

        acquireSlot(code);
        JRSwapFileVirtualizer virtualizer = null;
        try {
            ExportFormat effective = format == ExportFormat.XLS ? ExportFormat.XLSX : format; // .xls cũ → xlsx
            String fileName = safeName(report.getCode()) + "." + effective.ext();

            // Chế độ DỮ LIỆU: stream thẳng từ query → SXSSF/CSV (RAM ~hằng số, bỏ qua fill Jasper).
            if (rowTap == null && connection == null && flag(report.getDataExportMode())
                    && (effective == ExportFormat.XLSX || effective == ExportFormat.CSV)) {
                writeDataExport(report, compiled, jasperParams, effective, out);
                return new ExportMeta(effective.mimeType(), fileName);
            }

            // Virtualizer: đẩy trang đã render ra đĩa → giảm mạnh RAM giai đoạn fill (benchmark: PDF ~3.2×).
            virtualizer = newVirtualizer();
            if (virtualizer != null) {
                jasperParams.put(JRParameter.REPORT_VIRTUALIZER, virtualizer);
            }
            if (rowTap != null) {
                // Tham số built-in của executer sql/plsql — xem RowTap.
                jasperParams.put(RowTap.PARAM, rowTap);
            }
            if (connection != null) {
                writeExport(JasperFillManager.fillReport(compiled, jasperParams, connection), format, out);
                return new ExportMeta(effective.mimeType(), fileName);
            }
            try (Connection conn = dataSourceManager.getConnection(report.getReportConnectionId())) {
                JasperPrint print = JasperFillManager.fillReport(compiled, jasperParams, conn);
                writeExport(print, format, out);
                return new ExportMeta(effective.mimeType(), fileName);
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Thực thi báo cáo [{}] lỗi: {}", code, e.getMessage());
            throw executionFailure(report, e);
        } finally {
            if (virtualizer != null) {
                virtualizer.cleanup(); // xóa file swap
            }
            exportSlots.release();
        }
    }

    /**
     * Lỗi trả người dùng khi thực thi báo cáo thất bại: lỗi nghiệp vụ do package chủ động ném
     * ({@code RAISE_APPLICATION_ERROR}) hiện nguyên câu; lỗi khác hiện kèm chi tiết, trừ báo cáo bật
     * {@code reportView.genericExecutionError} chỉ hiện câu chung (chi tiết đã ghi log ở bên gọi).
     */
    ValidationException executionFailure(ReportConfig report, Exception e) {
        String userError = OracleUserError.messageOf(e);
        if (userError != null) {
            return new ValidationException(userError);
        }
        if (genericExecutionError(report)) {
            return new ValidationException(messageHelper.getMessage("reportExecution.genericFailed"));
        }
        return new ValidationException(messageHelper.getMessage("reportExecution.failed", rootMessage(e)));
    }

    /** Báo cáo có bật ẩn chi tiết lỗi kỹ thuật ({@code reportView.genericExecutionError}, spec 003 FR-014a) không. */
    private boolean genericExecutionError(ReportConfig report) {
        return ReportParameterRules.viewFlag(getParameters(report.getReportConfigId()), "genericExecutionError");
    }

    /** Tham số Jasper của lần xuất: tham số người nhập đã đổi kiểu + tham số dựng sẵn + cấp đơn vị thấp nhất. */
    private Map<String, Object> exportParams(ReportConfig report, Map<String, Object> rawParams,
                                             Map<String, Object> builtIns) {
        List<ReportParameter> params = getParameters(report.getReportConfigId());
        Map<String, Object> jasperParams = convertParams(params, rawParams == null ? Map.of() : rawParams);
        if (!builtIns.containsKey(INSTANCE_PARAM)) ReportParameterRules.validate(params, jasperParams, false);
        jasperParams.putAll(builtIns);
        if (report.getLowestOrgLevel() != null && !report.getLowestOrgLevel().isBlank()) {
            jasperParams.putIfAbsent(LOWEST_LEVEL_PARAM, report.getLowestOrgLevel().trim());
        }
        return jasperParams;
    }

    private String requireTemplateKey(ReportConfig report, Map<String, Object> jasperParams) {
        String templateKey = chooseTemplateKey(report, jasperParams);
        if (templateKey == null || templateKey.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("reportExecution.template.missing"));
        }
        return templateKey;
    }

    /** Giành 1 suất xuất (chống quá nhiều báo cáo nặng chạy song song gây OOM). */
    private void acquireSlot(String code) {
        try {
            if (!exportSlots.tryAcquire(acquireTimeoutMs, TimeUnit.MILLISECONDS)) {
                throw new ValidationException(messageHelper.getMessage("reportExecution.busy"));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ValidationException(messageHelper.getMessage("reportExecution.interrupted", code));
        }
    }

    /** Tạo virtualizer file-swap cho một lần fill (null nếu tắt). Nhớ cleanup() sau khi xong. */
    private JRSwapFileVirtualizer newVirtualizer() {
        if (!virtualizerEnabled) {
            return null;
        }
        String dir = (virtualizerSwapDir == null || virtualizerSwapDir.isBlank())
                ? System.getProperty("java.io.tmpdir")
                : virtualizerSwapDir;
        File d = new File(dir);
        if (!d.exists()) {
            d.mkdirs();
        }
        JRSwapFile swap = new JRSwapFile(d.getAbsolutePath(), 4096, 100);
        return new JRSwapFileVirtualizer(Math.max(1, virtualizerMaxPages), swap, true);
    }

    /** Chọn object key template: variant đầu tiên có scriptApply MVEL đúng; nếu không → template chính. */
    private String chooseTemplateKey(ReportConfig report, Map<String, Object> params) {
        List<ReportTemplate> variants = templateRepository.findByReportConfigIdAndStatusOrderByNameAsc(report.getReportConfigId(), 1);
        for (ReportTemplate v : variants) {
            if (matchesScript(v.getScriptApply(), params) && v.getTemplateObjectKey() != null) {
                return v.getTemplateObjectKey();
            }
        }
        return report.getTemplateObjectKey();
    }

    private boolean matchesScript(String script, Map<String, Object> params) {
        if (script == null || script.isBlank()) {
            return false;
        }
        try {
            Object result = MVEL.eval(script, new HashMap<>(params));
            if (result instanceof Boolean b) {
                return b;
            }
            return result != null && "1".equals(String.valueOf(result).trim());
        } catch (Exception e) {
            log.warn("scriptApply MVEL lỗi, bỏ qua variant: {}", e.getMessage());
            return false;
        }
    }

    /** Compile theo object key (đọc JRXML từ storage khi cache miss; key đổi mỗi lần sửa nên cache luôn đúng). */
    private JasperReport compile(String templateKey) {
        return compiledCache.computeIfAbsent(templateKey, k -> {
            String jrxml = templateStorage.read(k);
            if (jrxml == null || jrxml.isBlank()) {
                throw new ValidationException(messageHelper.getMessage("reportExecution.template.unreadable"));
            }
            try {
                return JasperCompileManager.compileReport(
                        new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception e) {
                // Log NGUYÊN stack: JasperReports gói lỗi SAX/schema vào một JRException có message
                // cụt lủn ("Unable to load report") và KHÔNG set cause, nên nếu chỉ ném message thì
                // mất sạch dòng/cột XML sai — không cách nào chẩn đoán.
                log.error("Biên dịch JRXML lỗi, templateKey={}", k, e);
                throw new ValidationException(
                        messageHelper.getMessage("reportExecution.template.compileFailed", causeChain(e)), e);
            }
        });
    }

    /** Convert giá trị tham số theo kiểu dữ liệu khai báo (String/Long/Double/Date/Boolean). */
    private Map<String, Object> convertParams(List<ReportParameter> params, Map<String, Object> raw) {
        Map<String, Object> out = new HashMap<>();
        for (ReportParameter p : params) {
            String key = p.getHiddenName();
            Object value = raw.get(key);
            if ((value == null || (value instanceof String s && s.isEmpty())) && !isExplicitSearchOnlyNull(p, raw)) {
                var defaultDate = ReportParameterRules.defaultDate(p, raw, java.time.LocalDate.now(java.time.ZoneId.systemDefault()));
                if (defaultDate != null && "Date".equals(p.getType())) {
                    out.put(key, java.sql.Date.valueOf(defaultDate));
                    continue;
                }
                value = p.getDefaultValue(); // fallback giá trị mặc định
            }
            out.put(key, convertValue(value, p.getType(), p.getFormat(), key));
        }
        return out;
    }

    /**
     * Tham số chỉ của bộ lọc Tìm kiếm ({@code PARAM_USAGE = SEARCH}) mà body GỬI null tường minh = lần Lập báo cáo
     * (FE {@code createRequestParams}): giữ null, không lấp bằng {@code DEFAULT_VALUE} — lấp vào là điều kiện lọc mặc
     * định (vd Nguồn = hệ thống, Cấp = Tất cả) lọt vào bản lập và thủ tục không phân biệt được Lập với Xem.
     * Thiếu hẳn khoá (client gọi API không gửi) thì vẫn dùng mặc định như cũ.
     */
    static boolean isExplicitSearchOnlyNull(ReportParameter param, Map<String, Object> raw) {
        return SEARCH_ONLY.equalsIgnoreCase(param.getParamUsage()) && raw.containsKey(param.getHiddenName())
                && raw.get(param.getHiddenName()) == null;
    }

    private Object convertValue(Object value, String type, String format, String key) {
        if (value == null) {
            return null;
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return switch (type == null ? "String" : type) {
                case "Long" -> Long.parseLong(s);
                case "Double" -> Double.parseDouble(s);
                case "Boolean" -> Boolean.parseBoolean(s);
                case "Date" -> ReportDateParamParser.parse(s, format);
                default -> String.valueOf(value);
            };
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("reportExecution.param.invalidType", key, type));
        }
    }

    /** Ghi kết quả ra OutputStream theo định dạng (không dựng byte[] toàn bộ). */
    private void writeExport(JasperPrint print, ExportFormat format, OutputStream out) throws JRException {
        switch (format) {
            case PDF -> JasperExportManager.exportReportToPdfStream(print, out);
            case XLSX, XLS -> {
                JRXlsxExporter exporter = new JRXlsxExporter();
                exporter.setExporterInput(new SimpleExporterInput(print));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out));
                exporter.exportReport();
            }
            case DOCX -> {
                JRDocxExporter exporter = new JRDocxExporter();
                exporter.setExporterInput(new SimpleExporterInput(print));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out));
                exporter.exportReport();
            }
            case CSV -> {
                JRCsvExporter exporter = new JRCsvExporter();
                exporter.setExporterInput(new SimpleExporterInput(print));
                exporter.setExporterOutput(new SimpleWriterExporterOutput(out, StandardCharsets.UTF_8.name()));
                exporter.exportReport();
            }
            case HTML -> {
                HtmlExporter exporter = new HtmlExporter();
                exporter.setExporterInput(new SimpleExporterInput(print));
                exporter.setExporterOutput(new SimpleHtmlExporterOutput(out));
                exporter.exportReport();
            }
        }
    }

    // ================= Chế độ xuất DỮ LIỆU (stream từ query, bỏ qua Jasper fill) =================

    /** U+FEFF — khai bằng mã số để source không chứa ký tự vô hình. */
    private static final char BOM = (char) 0xFEFF;

    /** Placeholder tham số trong query Jasper: $P{name} (bind ?) và $P!{name} (chèn literal). */
    private static final Pattern QUERY_PARAM = Pattern.compile("\\$P(!)?\\{\\s*(\\w+)\\s*\\}");

    /**
     * Giá trị hợp lệ cho chèn literal $P!{} — chỉ số/định danh/danh sách phân tách bởi dấu phẩy.
     * Chặn SQL injection (nháy, dấu ;, --, /*, ngoặc, khoảng trắng lạ...) từ tham số người dùng.
     */
    private static final Pattern SAFE_LITERAL = Pattern.compile("^[A-Za-z0-9_.,\\s-]*$");

    /**
     * Xuất bảng phẳng từ CHÍNH câu query của báo cáo (không render layout JRXML) → SXSSF/CSV streaming.
     * RAM gần như hằng số (không dựng JasperPrint). Yêu cầu báo cáo có query SQL.
     */
    private void writeDataExport(ReportConfig report, JasperReport compiled,
                                 Map<String, Object> params, ExportFormat format, OutputStream out) throws Exception {
        JRQuery query = compiled.getQuery();
        String rawSql = query != null ? query.getText() : null;
        if (rawSql == null || rawSql.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("reportExecution.dataExport.noQuery"));
        }
        List<String> binds = new ArrayList<>();
        String sql = translateQuery(rawSql, params, binds);

        try (Connection conn = dataSourceManager.getConnection(report.getReportConnectionId());
             RefCursorCall.QueryCursor cursor = RefCursorCall.open(conn, sql, binds, params::get, 1000)) {
            ResultSet rs = cursor.resultSet(); // stream dữ liệu từ DB
            if (format == ExportFormat.CSV) {
                writeCsvFromResultSet(rs, out);
            } else {
                writeSxssfFromResultSet(rs, out);
            }
        }
    }

    /** Dịch query Jasper sang JDBC: $P{x} → ? (bind theo thứ tự), $P!{x} → chèn thẳng giá trị. */
    private String translateQuery(String rawSql, Map<String, Object> params, List<String> binds) {
        Matcher m = QUERY_PARAM.matcher(rawSql);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            boolean literal = "!".equals(m.group(1));
            String name = m.group(2);
            if (literal) {
                // $P!{} chèn thẳng vào SQL → BẮT BUỘC allowlist để chống SQL injection từ tham số người dùng.
                String v = params.get(name) == null ? "" : String.valueOf(params.get(name));
                if (!SAFE_LITERAL.matcher(v).matches()) {
                    throw new ValidationException(
                            messageHelper.getMessage("reportExecution.param.notAllowed", name));
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(v));
            } else {
                binds.add(name);
                m.appendReplacement(sb, "?");
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Ghi ResultSet ra .xlsx bằng SXSSF (giữ tối đa 100 dòng trong RAM). Cột = cột SELECT của query. */
    private void writeSxssfFromResultSet(ResultSet rs, OutputStream out) throws SQLException, IOException {
        ResultSetMetaData md = rs.getMetaData();
        int cols = md.getColumnCount();
        SXSSFWorkbook wb = new SXSSFWorkbook(100);
        wb.setCompressTempFiles(true);
        try {
            SXSSFSheet sheet = wb.createSheet("Data");
            CreationHelper helper = wb.getCreationHelper();
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(helper.createDataFormat().getFormat("dd/mm/yyyy hh:mm:ss"));

            Row header = sheet.createRow(0);
            for (int c = 1; c <= cols; c++) {
                header.createCell(c - 1).setCellValue(columnLabel(md, c));
            }
            int r = 1;
            while (rs.next()) {
                Row row = sheet.createRow(r++);
                for (int c = 1; c <= cols; c++) {
                    setSxssfCell(row.createCell(c - 1), rs.getObject(c), dateStyle);
                }
            }
            wb.write(out);
        } finally {
            wb.dispose(); // xóa file tạm streaming của SXSSF
            wb.close();
        }
    }

    private static void setSxssfCell(Cell cell, Object v, CellStyle dateStyle) {
        if (v == null) {
            return;
        }
        switch (v) {
            case Number n -> cell.setCellValue(n.doubleValue());
            case Boolean b -> cell.setCellValue(b);
            case java.util.Date d -> {
                cell.setCellValue(d);
                cell.setCellStyle(dateStyle);
            }
            default -> cell.setCellValue(String.valueOf(v));
        }
    }

    /** Ghi ResultSet ra CSV (UTF-8 + BOM để Excel mở đúng), stream từng dòng. */
    private void writeCsvFromResultSet(ResultSet rs, OutputStream out) throws SQLException, IOException {
        ResultSetMetaData md = rs.getMetaData();
        int cols = md.getColumnCount();
        Writer w = new OutputStreamWriter(out, StandardCharsets.UTF_8);
        w.write(BOM); // BOM
        for (int c = 1; c <= cols; c++) {
            if (c > 1) {
                w.write(',');
            }
            w.write(csvEscape(columnLabel(md, c)));
        }
        w.write("\r\n");
        while (rs.next()) {
            for (int c = 1; c <= cols; c++) {
                if (c > 1) {
                    w.write(',');
                }
                Object v = rs.getObject(c);
                w.write(csvEscape(v == null ? "" : String.valueOf(v)));
            }
            w.write("\r\n");
        }
        w.flush();
    }

    private static String csvEscape(String s) {
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0) {
            return s;
        }
        return '"' + s.replace("\"", "\"\"") + '"';
    }

    private static String columnLabel(ResultSetMetaData md, int c) throws SQLException {
        String label = md.getColumnLabel(c);
        return (label == null || label.isBlank()) ? md.getColumnName(c) : label;
    }

    private static boolean flag(Integer v) {
        return v != null && v == 1;
    }

    private static String safeName(String code) {
        return code == null ? "report" : code.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    /** Nối chuỗi message của toàn bộ cause chain (để chẩn đoán lỗi Jasper vốn lồng nhiều tầng). */
    private static String causeChain(Throwable e) {
        if (e == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Throwable cur = e;
        int depth = 0;
        while (cur != null && depth < 6) {
            if (cur.getMessage() != null) {
                if (!sb.isEmpty()) {
                    sb.append(" | ");
                }
                sb.append(cur.getMessage());
            }
            cur = cur.getCause();
            depth++;
        }
        return !sb.isEmpty() ? sb.toString() : e.toString();
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur.getMessage() != null ? cur.getMessage() : cur.toString();
    }

    /** Kết quả xuất (giữ trong bộ nhớ): nội dung + mime + tên file. */
    public record ExportResult(byte[] content, String mimeType, String fileName) {
        @Override
        public boolean equals(Object o) {
            return o instanceof ExportResult(byte[] c, String m, String f)
                    && Arrays.equals(content, c)
                    && Objects.equals(mimeType, m)
                    && Objects.equals(fileName, f);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(mimeType, fileName) + Arrays.hashCode(content);
        }

        @Override
        public String toString() {
            return "ExportResult[content=" + (content == null ? "null" : content.length + " bytes")
                    + ", mimeType=" + mimeType + ", fileName=" + fileName + "]";
        }
    }

    /** Metadata kết quả xuất khi ghi ra stream (không giữ nội dung trong RAM). */
    public record ExportMeta(String mimeType, String fileName) {
    }
}
