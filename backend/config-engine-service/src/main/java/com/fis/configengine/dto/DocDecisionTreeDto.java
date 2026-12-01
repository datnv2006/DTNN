package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Cây Quyết định cho chế độ Tiến trình: chuỗi Quyết định cấp trên + các nhánh Chi cục. Bộ bước chứng từ của nhánh FE
 * đọc từ BPMN; ở đây chỉ trả các chứng từ đã lập để FE gắn vào bước theo mã loại chứng từ (+ Loại kiểm tra).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocDecisionTreeDto {

    /** Quy trình nghiệp vụ của gốc cây, để mở từ màn QLCL không cần ngữ cảnh menu. */
    private String processKey;

    /** Id chứng từ GỐC của cây (văn bản cấp cao nhất đi ngược liên kết DECISION từ chứng từ đang mở). */
    private Long rootDocHeaderId;

    /**
     * Khoá đệm của cây cho FE: hai chứng từ mở ra cùng {@code treeKey} thì nhận ĐÚNG cùng một cây (cùng gốc và cùng đoạn
     * chuỗi quyết định mà cây phụ thuộc — chuỗi tới QĐ sinh nhánh / QĐ đầu nhánh). {@link #rootDocHeaderId} một mình chưa đủ:
     * mở từ chính QĐ cấp trên (chưa đi qua QĐ sinh nhánh) ra cây khác mở từ chứng từ của nhánh. Dạng
     * {@code <mô hình>:<id>,<id>…}; chỉ để so bằng, không phân tích.
     */
    private String treeKey;

    /** Từ cấp cao nhất xuống Quyết định sinh nhánh (thường cấp Cục); không có Quyết định sinh nhánh thì tới QĐ đang mở. */
    @Builder.Default
    private List<Node> chain = new ArrayList<>();

    /** Nhánh Chi cục theo cột Chi cục trong lưới của Quyết định cuối chuỗi, kèm Quyết định đã lập cho nhánh. */
    @Builder.Default
    private List<Branch> branches = new ArrayList<>();

    /**
     * Mã loại chứng từ lập sau mốc Kết thúc của nhánh ({@code DOC_EXECUTION_CONFIG.finish-exempt-doc-types}, vd Báo cáo kết quả)
     * — FE đặt bước của chúng sau node Kết thúc.
     */
    @Builder.Default
    private List<String> afterFinishDocTypes = new ArrayList<>();

    /**
     * Mã loại chứng từ lập nhiều bản trong một nhánh (AP_DOMAIN {@code IMPORT_MULTI_RECORD_DOC_TYPE}) — FE dựng node
     * nhóm N, bản ghi N.1, N.2…, nút thêm luôn hiện; loại khác một bản ghi mỗi nhánh (quy-uoc-ql-nk.md §Tiến trình).
     */
    @Builder.Default
    private List<String> multiRecordDocTypes = new ArrayList<>();

    /**
     * QĐ sinh nhánh (cấp Cục) khác cùng chuỗi thay thế với QĐ cuối {@link #chain} — QĐ cũ và QĐ thay thế là các node gốc
     * NGANG CẤP, mỗi node một bộ nhánh riêng (0-thiet-ke-tong-quan.md §4.3.2, BA chốt vòng 6–7). Chỉ gồm bản Đã duyệt /
     * Hết hiệu lực; sắp theo {@code docHeaderId}. Rỗng = QĐ chưa bị thay / chưa thay QĐ nào.
     */
    @Builder.Default
    private List<PeerRoot> peerRoots = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PeerRoot {
        private Node node;
        @Builder.Default
        private List<Branch> branches = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Node {
        private Long docHeaderId;
        private String docNo;
        private String docTypeCode;
        /** ChuaThucHien / DangThucHien / HoanThanh. */
        private String executionStatus;
        /** Trường động của Quyết định (cấp đơn vị, đơn vị ban hành, loại quyết định…) — FE tự chọn khoá để hiển thị. */
        private Map<String, String> attrs;
        /** Mã trạng thái duyệt (DOC_HEADER.APPROVAL_STATUS). */
        private String approvalStatus;
        /** Tên trạng thái duyệt theo AP_DOMAIN APPROVE_STATUS — FE hiện thẳng, không dịch theo mã. */
        private String approvalStatusName;
        /** Hết hiệu lực (đã bị văn bản khác thay thế): node chỉ đọc, đứng trước bản thay thế, không Bắt đầu/Kết thúc. */
        private boolean expired;
        /**
         * Văn bản mở nhánh: đúng Loại văn bản mở nhánh của quy trình, căn cứ QĐ cấp Cục của cây, Đơn vị ban hành = Chi
         * cục của nhánh (0-thiet-ke-tong-quan.md §4.3.2) — FE lấy làm node Chi cục.
         */
        private boolean branchOpening;
        /**
         * Văn bản phụ đứng đầu nhánh, trước khối nhập kho (vd QĐ giao nhiệm vụ của nhánh điều chuyển nội bộ — nhánh không
         * có chứng từ riêng trước khối nhập kho). false: QĐ xử lý chênh lệch đứng sau BB / BC kiểm kê.
         */
        private boolean leading;
        /** Mã nhánh lưu trên Quyết định ({@code DOC_HEADER.BRANCH_KEY}); null = không thuộc nhánh / dữ liệu cũ. */
        private String branchKey;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Branch {
        /** Chi cục ({@code WAREHOUSE.WAREHOUSE_ID}); null khi Quyết định con không suy ra được Chi cục. */
        private Long branchUnitId;
        private String branchName;
        /** Quyết định đã lập cho nhánh, theo thứ tự lập: giao nhiệm vụ trước, Quyết định con của nó sau. */
        @Builder.Default
        private List<Node> decisions = new ArrayList<>();
        /** Chứng từ đã lập của nhánh (liên kết DECISION tới Quyết định của nhánh), theo thứ tự lập. */
        @Builder.Default
        private List<Doc> docs = new ArrayList<>();
        /** Nhánh đã Kết thúc nhập hàng (Quyết định đầu nhánh Hoàn thành). */
        private boolean ended;
        /**
         * Xuất: nhánh quá hạn thực hiện — qua hết hạn hiệu lực mà chưa Kết thúc ⇒ toàn nhánh chỉ xem
         * (quyet-dinh-xuat-giao-nhiem-vu.md §6.4, BR9a).
         */
        private boolean overdue;
        /** Xuất: hạn hiệu lực ISO yyyy-MM-dd (gia hạn đã duyệt gần nhất, không thì Thời gian thực hiện đến ngày); null = không có hạn. */
        private String deadline;
        /** Xuất: số ngày đã quá hạn (0 khi chưa quá hạn). */
        private long overdueDays;
        /**
         * Nhánh đã "Bắt đầu thực hiện nhập hàng" (chiều nhập: Chi cục có trong {@code EXEC_STARTED_BRANCHES} — bấm ⊕ xác
         * nhận; nhánh đã Kết thúc; hoặc dữ liệu cũ: có chứng từ lập trước {@code DOC_EXECUTION_CONFIG.legacy-start-before}).
         * QĐ / văn bản mở nhánh có sẵn KHÔNG làm nhánh bắt đầu. false = cây chỉ hiện node Chi cục với nút ⊕
         * (0-thiet-ke-tong-quan.md §4.3.2). Chiều xuất: theo nút "+" của QĐ Chi cục.
         */
        @Builder.Default
        private boolean started = true;

        /**
         * Nhánh nhập chưa Bắt đầu được: thông báo nêu văn bản mở nhánh còn thiếu (0-thiet-ke-tong-quan.md §4.3.2) — FE
         * hiện ngay khi bấm "+", không mở popup xác nhận. null = Bắt đầu được.
         */
        private String startBlockedReason;

        /**
         * Id gọi {@code POST /business-minutes/{id}/start-execution} cho node Chi cục này (chiều nhập, kèm
         * {@link #branchUnitId}): nhánh sinh từ bảng phân bổ = QĐ sinh nhánh (gốc chứa nhánh, kể cả gốc ngang cấp);
         * nhánh của QĐ Chi cục tự phát sinh = chính QĐ đó (bản đang hiệu lực) — kể cả khi QĐ có căn cứ QĐ Cục nằm trong
         * {@link DocDecisionTreeDto#getChain()} (vd QĐ kiểm kê đột xuất căn cứ QĐ kiểm kê từ Cục, QĐ ĐCNB Chi cục căn cứ
         * QĐ điều chuyển giữa các Chi cục — 0-thiet-ke-tong-quan.md §4.3.2). Xuất: QĐ cấp Chi cục của nhánh. null = BE
         * không xác định (FE dùng cách suy cũ).
         */
        private Long startDocHeaderId;

        /** Verified branch facts consumed by BPMN treeWhen/finishWhen. Missing facts are unknown. */
        @Builder.Default
        private Map<String, String> conditionContext = Map.of();

        /** Approved supplementary decisions, shown as readonly records before the import documents. */
        @Builder.Default
        private List<Node> supplementaryDecisions = new ArrayList<>();

        /**
         * Nhánh chỉ đọc: Chi cục có ở cả bảng phân bổ của QĐ Cục cũ — dưới QĐ thay thế node Chi cục chỉ để tra cứu, không
         * ⊕ / Kết thúc; Chi cục tiếp tục nhập trên nhánh của QĐ {@link #continuedOnDocHeaderId} (BA chốt vòng 7).
         */
        private boolean readOnly;
        /** QĐ Cục (bản cũ) giữ nhánh đang nhập của Chi cục — chỉ có khi {@link #readOnly}. */
        private Long continuedOnDocHeaderId;
        private String continuedOnDocNo;

        /**
         * Mã nhánh lưu riêng ({@code DOC_HEADER.BRANCH_KEY} = {@code <id QĐ sinh nhánh>:<id Chi cục>}) — khoá chứng từ ↔ nhánh,
         * không đổi khi thay văn bản mở nhánh (BA chốt vòng 9 Q1). null = nhánh chưa xác định được (FE dùng cách suy cũ).
         */
        private String branchKey;

        /**
         * Nhánh kiểm kê: từng nhà kho đã có BB kiểm kê (theo thứ tự gặp) — BC kiểm kê lập theo từng nhà kho (BA chốt vòng 8
         * Q32). Rỗng = không phải nhánh kiểm kê.
         */
        @Builder.Default
        private List<StocktakeStorehouse> stocktakeStorehouses = new ArrayList<>();

        /**
         * Mã loại chứng từ đang khoá ⊕ trong nhánh (vd BB kiểm kê khi nhánh đã có BC kiểm kê Chờ duyệt / Đã duyệt — BA chốt
         * vòng 8 Q9). BE cũng chặn khi lưu.
         */
        @Builder.Default
        private List<String> lockedDocTypes = new ArrayList<>();
    }

    /** Một nhà kho của nhánh kiểm kê và ngữ cảnh điều kiện riêng của nó (cùng khoá với {@link Branch#getConditionContext()}). */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StocktakeStorehouse {
        /** Giá trị ô Nhà kho trên BB kiểm kê (id kho). */
        private String storehouseId;
        private String storehouseName;
        /** Mọi BB kiểm kê của nhà kho đã Đã duyệt — chỉ khi đó mới lập được BC kiểm kê của nhà kho. */
        private boolean minutesApproved;
        /**
         * {@code STOCKTAKE_HAS_DIFFERENCE} = 'true' / 'false' của RIÊNG nhà kho (chỉ có khi {@link #minutesApproved} và số liệu
         * đủ) — FE so với {@code treeWhen} của node BC kiểm kê để biết nhà kho lập loại BC nào.
         */
        @Builder.Default
        private Map<String, String> conditionContext = Map.of();
        /**
         * Loại BC kiểm kê nhà kho đã có một bản còn hiệu lực (khác Từ chối / Đã hủy) — FE ẩn ⊕ của loại đó ở dòng nhà kho
         * (BA chốt vòng 8 Q32: một BC / nhà kho; luật nhánh {@code STOCKTAKE_ONE_REPORT_PER_STOREHOUSE}). BE vẫn chặn khi lưu
         * bằng luật trường {@code UNIQUE_SCOPED}.
         */
        @Builder.Default
        private List<String> lockedDocTypes = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Doc {
        private Long docHeaderId;
        private String docNo;
        private String docTypeCode;
        private String approvalStatus;
        /** Loại kiểm tra (INSPECTION_KIND_LT: 0 trước / 1 sau khi nhập kho) — FE gắn BBLM, BBBGM vào đúng nhóm KTCL. */
        private String inspectionKind;
        /** Loại chứng từ lập sau mốc Kết thúc (Báo cáo kết quả): còn Chờ duyệt vẫn không chặn Kết thúc xuất hàng. */
        private boolean finishExempt;
        /** Số hợp đồng ghi trên chứng từ (vd Lệnh nhập/xuất kho) — FE điền sẵn + khoá Số HĐ khi lập biên bản QLCL từ nhánh. */
        private String contractNo;
        /** Số phiếu (DOC_HEADER.VOUCHER_NO) — node Nhập hàng vào kho gắn với Phiếu nhập kho theo số này. */
        private String voucherNo;
        /**
         * Trạng thái suy ra của node không có vòng đời văn bản (Nhập hàng vào kho — {@code DOC_EXECUTION_CONFIG.serial-progress}):
         * {@code DangNhap} / {@code HoanThanh} / {@code HuyTheoPhieu}; null với chứng từ thường (dùng approvalStatus).
         */
        private String progressStatus;
        private String progressStatusName;
        /** Số lượng đã nhập serial / Số lượng thực nhập theo phiếu — chỉ có khi {@link #progressStatus} khác null. */
        private BigDecimal progressQty;
        private BigDecimal expectedQty;
        /** Nhánh đã Kết thúc nhập hàng ⇒ không Hủy được chứng từ (quy-uoc-ql-nk.md §4); chứng từ lập sau Kết thúc không khoá. */
        private boolean cancelLocked;
        /** Mã nhánh lưu trên chứng từ ({@code DOC_HEADER.BRANCH_KEY}); null = dữ liệu cũ chưa gán. */
        private String branchKey;
        /**
         * Nhà kho của BB / BC kiểm kê (ô Nhà kho, không có thì ô kho — cùng khoá {@link StocktakeStorehouse#getStorehouseId()})
         * — FE gắn BC kiểm kê vào đúng dòng nhà kho trên cây (BA chốt vòng 8 Q32). null với chứng từ khác.
         */
        private String storehouseId;
    }
}
