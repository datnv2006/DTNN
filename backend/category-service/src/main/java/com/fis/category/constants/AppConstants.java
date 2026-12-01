package com.fis.category.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AppConstants {

    // ========== STATUS CONSTANTS ==========
    public static final class Status {
        private Status() {
        }

        public static final String INACTIVE = "0";
    }

    /** GOODS_COMPONENT.COMPONENT_TYPE */
    public static final class ComponentType {
        private ComponentType() {
        }

        public static final String ACCESSORY = "ACCESSORY";
        public static final String PART = "PART";
    }

    public static final class GoodsScope {
        private GoodsScope() {
        }

        public static final String BO_NGANH = "BO_NGANH";
    }

    /** Tên bảng chứng từ chủ dùng cho DOC_LINE.OWNER_TABLE */
    public static final class DocOwnerTable {
        private DocOwnerTable() {
        }

        public static final String STOCK_ORDER = "STOCK_ORDER";
        public static final String STOCK_VOUCHER = "STOCK_VOUCHER";
        public static final String TALLY_SHEET = "TALLY_SHEET";
        public static final String BUSINESS_MINUTES = "BUSINESS_MINUTES";
    }

    /**
     * WF_DRAFT.DRAFT_STATUS — trạng thái bản thiết kế quy trình BPMN.
     * Danh mục mềm AP_DOMAIN(TYPE='WF_DRAFT_STATUS'), không FK cứng (§15).
     */
    public static final class WfDraftStatus {
        private WfDraftStatus() {
        }

        /** Mới vẽ, chưa đồng bộ engine. */
        public static final String DRAFT = "DRAFT";
        /** Đã đồng bộ rồi sửa tiếp — cần đồng bộ lại. */
        public static final String MODIFIED = "MODIFIED";
        /** Đã đồng bộ vào engine — đặt bởi {@code WfDraftDeployServiceImpl} (POST /wf-draft/deploy). */
        public static final String PUBLISHED = "PUBLISHED";
    }

    /**
     * Giá trị OBJECT_TYPE dùng cho DOCUMENT_LINK.OBJECT_TYPE (đa hình).
     * Khớp với tên bảng nghiệp vụ tương ứng.
     */
    public static final class ObjectType {
        private ObjectType(){
        }
        
        public static final String REGULATION_TYPES = "REGULATION_TYPES";
    }

}
