/**
 * Endpoint của các chức năng nghiệp vụ DTNN.
 *
 * File RIÊNG của project này — **cố ý KHÔNG khai vào `src/app/core/api.const.ts`** (file do đối tác
 * gửi và ghi đè mỗi lần cập nhật base). Trước khi tách, 2 khối `apDomain` + `wfDraft` nằm trong
 * file đó và mỗi lần copy base mới là mất → lỗi compile ngay.
 *
 * Đối tác đổi `api.const.ts` thì file này không bị ảnh hưởng; ngược lại thêm endpoint ở đây cũng
 * không tạo diff trên file của họ.
 */

/** category-service, vào qua predicate `/category/**` của api-gateway (xem backend/CLAUDE.md §1b). */
const categoryServiceContextPath = '/category/api';

/** cdtnn-manager auth endpoints, routed through the manager-service gateway path. */
const managerServiceContextPath = '/manager-service/cdtnn-manager';

/** report-service (phân hệ báo cáo động), vào qua predicate `/report/**` của api-gateway. */
const reportServiceContextPath = '/report/api';

/**
 * config-engine-service (chứng từ động nhập + xuất hàng), vào qua predicate `/config-engine/**` của
 * api-gateway (port 8104). Đổi tên từ inout-service 2026-09-29 — gateway vẫn giữ `/inout/**` làm alias.
 */
const configEngineServiceContextPath = '/config-engine/api';

/** import-service (nhập hàng) — nay dùng chung config-engine-service. */
const importServiceContextPath = configEngineServiceContextPath;

/** export-service (xuất hàng) — nay dùng chung config-engine-service. */
const exportServiceContextPath = configEngineServiceContextPath;

/**
 * inventory-service (lưu kho + quản lý chất lượng), vào qua predicate `/inventory/**` của api-gateway
 * (port 8103). Đổi tên từ control-quality 2026-09-29 — gateway vẫn giữ `/quality/**` làm alias.
 */
const inventoryServiceContextPath = '/inventory/api';

/** notify-service — inbox cá nhân và SSE realtime qua api-gateway. */
const notifyServiceContextPath = '/notify/api';

/** Mã app WEB của web nghiệp vụ này trong NTF_CLIENT_APP (notify-service) — xem `apiDtnn.notification`. */
export const NOTIFY_WEB_APP_CODE = 'DTNN_WEB';

/**
 * Bảng chứng từ (thuộc tính `docTable` khai trên designer) → base path REST của nó.
 *
 * Sở dĩ tra được bằng một bảng thay vì mỗi phiếu một service: 6 controller chứng từ đều theo
 * cùng một bộ đường dẫn (`/create`, `/update`, `/{id}`, `/delete/{id}`, `/search`). Nhờ vậy
 * `DocumentApiService` chỉ cần biết `docTable` lấy từ BPMN là gọi đúng chỗ — thêm phiếu mới dùng
 * bảng đã có thì **không phải viết service mới**.
 *
 * 5 loại biên bản khác nhau (nhập đầy kho, nghiệm thu bảo quản, lấy mẫu, bàn giao mẫu, bàn giao
 * hồ sơ) dùng chung `BUSINESS_MINUTES`; phân biệt bằng `docType`, không phải bằng bảng.
 */
export const DOC_TABLE_BASE_PATH: Readonly<Record<string, string>> = {
  // biome-ignore lint/style/useNamingConvention: Constant keys
  DECISION: `${importServiceContextPath}/decision`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  PLAN: `${importServiceContextPath}/plan`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  STOCK_ORDER: `${importServiceContextPath}/stock-order`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  STOCK_VOUCHER: `${importServiceContextPath}/stock-voucher`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  TALLY_SHEET: `${importServiceContextPath}/tally-sheet`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  BUSINESS_MINUTES: `${importServiceContextPath}/business-minutes`,
  // biome-ignore lint/style/useNamingConvention: Constant keys
  QUALITY_INSPECTION: `${inventoryServiceContextPath}/quality-inspection`,
};

/**
 * Bộ endpoint chuẩn của một chứng từ nhập hàng.
 *
 * 5 controller (`decision`, `stock-order`, `stock-voucher`, `tally-sheet`, `business-minutes`) đều
 * cùng một bộ đường dẫn nên khai bằng hàm thay vì gõ lại 11 dòng × 5 lần — thêm chứng từ mới chỉ
 * việc gọi `docApi(...)`.
 */
const docApi = (base: string) => ({
  search: `${base}/search`,
  byId: `${base}/{id}`,
  create: `${base}/create`,
  update: `${base}/update`,
  delete: `${base}/delete/{id}`,
  lines: `${base}/{id}/lines`,
  fields: `${base}/{id}/fields`,
  parties: `${base}/{id}/parties`,
  submit: `${base}/{id}/submit`,
  approve: `${base}/{id}/approve`,
  reject: `${base}/{id}/reject`,
  cancel: `${base}/{id}/cancel`,
  clone: `${base}/{id}/clone`,
});

export const apiDtnn = {
  /**
   * Danh sách Quản lý văn bản — config-engine-service `/document-management` (gộp `QDNH` + `QDXH`). Lập / sửa / xem / xóa dùng
   * API chứng từ động (`businessMinutes`), không có endpoint riêng ở đây.
   */
  documentManagement: {
    search: `${configEngineServiceContextPath}/document-management/search`,
    donVi: `${configEngineServiceContextPath}/document-management/don-vi`,
  },
  stockMovementLookup: {
    search: `${inventoryServiceContextPath}/stock-movement-lookup/search`,
    documents: `${inventoryServiceContextPath}/stock-movement-lookup/{id}/documents`,
    export: `${inventoryServiceContextPath}/stock-movement-lookup/export`,
    exportDocuments: `${inventoryServiceContextPath}/stock-movement-lookup/{id}/documents/export`,
  },
  /** Hệ thống › Số dư khởi tạo (config-engine-service, md luu-kho/so-du-khoi-tao.md). */
  openingBalance: {
    root: `${configEngineServiceContextPath}/opening-balance`,
    options: `${configEngineServiceContextPath}/opening-balance/options`,
    lock: `${configEngineServiceContextPath}/opening-balance/lock`,
    template: `${configEngineServiceContextPath}/opening-balance/template`,
    import: `${configEngineServiceContextPath}/opening-balance/import`,
  },
  warehousePermission: {
    tree: `${categoryServiceContextPath}/warehouse-permission/tree`,
    users: `${categoryServiceContextPath}/warehouse-permission/users`,
    node: `${categoryServiceContextPath}/warehouse-permission/node/{id}`,
    assignment: `${categoryServiceContextPath}/warehouse-permission/{id}`,
    my: `${categoryServiceContextPath}/warehouse-permission/my/{id}`,
  },
  auth: {
    me: `${managerServiceContextPath}/auth/me`,
  },

  /**
   * DECISION — Quyết định nhập hàng, bước 1 của quy trình nhập hàng (màn `/import/nhap-hang`).
   *
   * `lines` là lưới "Chi tiết quyết định nhập hàng" (DOC_LINE), `fields` là các ô không có cột riêng
   * trong bảng DECISION (Nguồn vốn, Đợt nhập, Kiểu nhập xuất, ĐVT — lưu EAV ở DOC_FIELD).
   * Form chi tiết KHÔNG cần gọi 2 endpoint đó: `create`/`update` nhận kèm `lines` + `extraFields`
   * và backend ghi trong cùng transaction.
   */
  decision: {
    search: `${importServiceContextPath}/decision/search`,
    byId: `${importServiceContextPath}/decision/{id}`,
    create: `${importServiceContextPath}/decision/create`,
    update: `${importServiceContextPath}/decision/update`,
    delete: `${importServiceContextPath}/decision/delete/{id}`,
    lines: `${importServiceContextPath}/decision/{id}/lines`,
    fields: `${importServiceContextPath}/decision/{id}/fields`,
    submit: `${importServiceContextPath}/decision/{id}/submit`,
    approve: `${importServiceContextPath}/decision/{id}/approve`,
    reject: `${importServiceContextPath}/decision/{id}/reject`,
    cancel: `${importServiceContextPath}/decision/{id}/cancel`,
    clone: `${importServiceContextPath}/decision/{id}/clone`,
  },

  /**
   * Các bước SAU quyết định của màn Nhập hàng (tab 2–5) — CRUD + luồng duyệt đầy đủ.
   *
   * 4 chứng từ đầu ở `import-service`; `qualityInspection` nằm ở `control-quality` (route gateway
   * `/quality/**`) và **chỉ đọc** ở màn này: filter bên đó chưa có `goodsClass`/`method` và ghi
   * chứng từ chất lượng là việc của phân hệ Quản lý chất lượng (CLAUDE.md §1b).
   *
   * Nhiều loại chứng từ nghiệp vụ dùng CHUNG một endpoint, phân biệt bằng trường phân loại:
   * `business-minutes` + `recordType`/`phase` (BB nhập đầy kho, BB nghiệm thu bảo quản, BB lấy
   * mẫu…), `tally-sheet` + `sheetType` (bảng kê cân hàng / bảng kê nhập vật tư).
   */
  importDoc: {
    stockOrder: docApi(`${importServiceContextPath}/stock-order`),
    stockVoucher: docApi(`${importServiceContextPath}/stock-voucher`),
    tallySheet: docApi(`${importServiceContextPath}/tally-sheet`),
    businessMinutes: {
      reserveNumber: `${importServiceContextPath}/business-minutes/reserve-number`,
      ...docApi(`${importServiceContextPath}/business-minutes`),
      render: `${importServiceContextPath}/business-minutes/render`,
      previewContent: `${importServiceContextPath}/business-minutes/{id}/preview-content`,
      /** Lưu (tạo/sửa) rồi gửi duyệt trong cùng transaction — body `{ minutes, submit }`. */
      saveAndSubmit: `${importServiceContextPath}/business-minutes/save-and-submit`,
      /** Hình thức ký/duyệt form được hiện theo chứng từ (rule ACTION_POLICY) — `?docTypeCode=&id=`. */
      approvalMethods: `${importServiceContextPath}/business-minutes/approval-methods`,
      /** Văn bản phê duyệt ký ngoài (multipart `document` + `files`) — trả `documentId` để gửi kèm submit. */
      documentUpload: `${importServiceContextPath}/documents/upload`,
      /** Danh sách chọn cho trường có nguồn SQL (câu SELECT nằm ở cấu hình, không gửi từ client). */
      fieldOptions: `${importServiceContextPath}/business-minutes/field-options`,
      /** Như `fieldOptions` nhưng nhiều trường trong một lần gọi (POST body `{ code, items }`). */
      fieldOptionsBatch: `${importServiceContextPath}/business-minutes/field-options/batch`,
      /** Lấy dữ liệu ngoài để điền form (DOC_TYPE_LOOKUP) — POST body `{ code, triggerField, value, values }`. */
      lookup: `${importServiceContextPath}/business-minutes/lookup`,
      /** Đích liên kết chứng từ (DOC_CROSS_REF) cho cột danh sách REF_DOC — POST body `{ docHeaderIds, linkTypes }`. */
      refLinks: `${importServiceContextPath}/business-minutes/ref-links`,
      /** Sinh sẵn dòng của lưới có nguồn (DOC_TYPE_GRID.SOURCE_KIND = SQL) — body `{ code, gridKey, params }`. */
      gridRows: `${importServiceContextPath}/business-minutes/grid-rows`,
      /** Chứng từ của Biên bản bàn giao hồ sơ Đã duyệt (PKTCL: Theo biên bản bàn giao hồ sơ số) — body `{ docNo }`. */
      handoverDossierRows: `${importServiceContextPath}/business-minutes/handover-dossier-rows`,
      /** Tải tệp cho cột WIDGET='FILE' của lưới (vd Tài liệu đính kèm) — FileStorageController của fis-file. */
      uploadFile: `${categoryServiceContextPath}/file/upload`,
      /** Tải văn bản sinh từ mẵu MinIO (PDF/Word) — GET /business-minutes/{id}/render?attachment=false|true */
      renderFile: `${importServiceContextPath}/business-minutes/{id}/render`,
      /** Xem trước văn bản từ dữ liệu ĐANG NHẬP trên form (chưa lưu / đang sửa chưa lưu) — POST body như lúc lưu, trả PDF. */
      renderPreview: `${importServiceContextPath}/business-minutes/render-preview`,
      /** Đọc tệp Excel để nhập dòng cho lưới (chỉ đọc, chưa ghi) — POST multipart `code` + `gridKey` + `file`. */
      gridImport: `${importServiceContextPath}/business-minutes/grid-import`,
      /** Xuất hàng theo serial: danh sách serial còn trong kho của phiếu (POST) · kiểm tra file nhập (POST multipart) · file mẫu (GET). */
      stockSerials: `${importServiceContextPath}/business-minutes/stock-serials`,
      serialImport: `${importServiceContextPath}/business-minutes/serial-import`,
      serialImportTemplate: `${importServiceContextPath}/business-minutes/serial-import/template`,
      /** Cây Quyết định của chế độ Tiến trình — chuỗi cấp trên + nhánh Chi cục, từ Quyết định bất kỳ trong chuỗi. */
      decisionTree: `${importServiceContextPath}/business-minutes/{id}/decision-tree`,
      /** Kết thúc nhập hàng — Quyết định (nhánh) đang thực hiện chuyển Hoàn thành. */
      finishExecution: `${importServiceContextPath}/business-minutes/{id}/finish-execution`,
      /** Đề nghị gia hạn thực hiện đang chờ người đăng nhập phê duyệt (thẻ đầu nhóm Đang chờ duyệt của Việc của tôi). */
      extensionPending: `${importServiceContextPath}/business-minutes/extension-requests/pending`,
      /** Phê duyệt / từ chối một đề nghị gia hạn — POST body `{ approvedEndDate?, comment? }`. */
      extensionApprove: `${importServiceContextPath}/business-minutes/extension-requests/{id}/approve`,
      extensionReject: `${importServiceContextPath}/business-minutes/extension-requests/{id}/reject`,
      /** Tải serial đã lưu của phiếu Xuất hàng theo serial — `serial-{số phiếu serial}.xlsx`, 4 cột như file mẫu nhập. */
      serialExport: `${importServiceContextPath}/business-minutes/{id}/serial-export`,
      /** Số bản ghi theo trạng thái duyệt cho tab trạng thái của danh sách — body như `search`, BE bỏ ô trạng thái. */
      countByStatus: `${importServiceContextPath}/business-minutes/count-by-status`,
      /** Mở lại hồ sơ xuất hàng đã Kết thúc — gỡ mốc Kết thúc, quyết định về Đang thực hiện. */
      reopenExecution: `${importServiceContextPath}/business-minutes/{id}/reopen-execution`,
      /** Bắt đầu thực hiện nhập hàng cho một Chi cục trên Quyết định sinh nhánh — body `{ branchUnitId }`, trả cây. */
      startExecution: `${importServiceContextPath}/business-minutes/{id}/start-execution`,
      /** Đối chiếu chỉ tiêu của nhánh trước khi Kết thúc nhập hàng (mặt hàng nhập thiếu + lý do đã ghi). */
      finishExecutionCheck: `${importServiceContextPath}/business-minutes/{id}/finish-execution/check`,
      /** Xuất danh sách ra Excel — POST /business-minutes/export, cùng body với `search`, trả tệp .xlsx (không phân trang). */
      export: `${importServiceContextPath}/business-minutes/export`,
    },
    /** Chỉ có `search` + `byId`: màn nhập hàng chỉ tra cứu phiếu KTCL, không lập. */
    qualityInspection: {
      search: `${inventoryServiceContextPath}/quality-inspection/search`,
      byId: `${inventoryServiceContextPath}/quality-inspection/{id}`,
    },
  },

  /**
   * DECISION — Quyết định/Văn bản xuất hàng, bước 1 của MỌI quy trình xuất (màn `/export/xuat-hang`).
   *
   * Cùng bảng `DECISION` với quyết định nhập hàng, tách nhau bằng cột `DIRECTION`; backend ép
   * `EXPORT` bằng hằng số nên FE không cần (và không được) gửi `direction`.
   *
   * KHÔNG có `parties`: `export-service` cố ý không map `DOC_PARTY` (backend/CLAUDE.md §1b).
   */
  exportDecision: {
    search: `${exportServiceContextPath}/decision/search`,
    byId: `${exportServiceContextPath}/decision/{id}`,
    create: `${exportServiceContextPath}/decision/create`,
    update: `${exportServiceContextPath}/decision/update`,
    delete: `${exportServiceContextPath}/decision/delete/{id}`,
    lines: `${exportServiceContextPath}/decision/{id}/lines`,
    fields: `${exportServiceContextPath}/decision/{id}/fields`,
    submit: `${exportServiceContextPath}/decision/{id}/submit`,
    approve: `${exportServiceContextPath}/decision/{id}/approve`,
    reject: `${exportServiceContextPath}/decision/{id}/reject`,
    cancel: `${exportServiceContextPath}/decision/{id}/cancel`,
    clone: `${exportServiceContextPath}/decision/{id}/clone`,
  },

  /** AP_DOMAIN — danh mục dùng chung key-value. */
  apDomain: {
    search: `${categoryServiceContextPath}/ap-domain/search`,
    create: `${categoryServiceContextPath}/ap-domain/create`,
    update: `${categoryServiceContextPath}/ap-domain/update`,
    delete: `${categoryServiceContextPath}/ap-domain/delete/{id}`,
    byTypeActive: `${categoryServiceContextPath}/ap-domain/by-type-active?type={type}`,
    byType: `${categoryServiceContextPath}/ap-domain/by-type?type={type}&status={status}`,
  },

  goodsCategory: {
    search: `${categoryServiceContextPath}/goods-category/search`,
    create: `${categoryServiceContextPath}/goods-category/create`,
    update: `${categoryServiceContextPath}/goods-category/update`,
    delete: `${categoryServiceContextPath}/goods-category/delete/{id}`,
    import: `${categoryServiceContextPath}/goods-category/import`,
    export: `${categoryServiceContextPath}/goods-category/export`,
    template: `${categoryServiceContextPath}/goods-category/template`,
    activeClasses: `${categoryServiceContextPath}/goods-category/active-classes`,
    uploadFile: `${categoryServiceContextPath}/file/upload`,
    downloadFile: `${categoryServiceContextPath}/goods-category/file/download`,
  },

  /** INSPECTION_ORG - Quản lý tổ chức đánh giá sự phù hợp (category-service) */
  inspectionOrg: {
    search: `${categoryServiceContextPath}/inspection-org/search`,
    create: `${categoryServiceContextPath}/inspection-org/create`,
    update: `${categoryServiceContextPath}/inspection-org/update`,
    delete: `${categoryServiceContextPath}/inspection-org/delete/{id}`,
    import: `${categoryServiceContextPath}/inspection-org/import`,
    export: `${categoryServiceContextPath}/inspection-org/export`,
    template: `${categoryServiceContextPath}/inspection-org/template`,
    /** Upload tệp đính kèm dùng endpoint file chung của category-service (như goodsCategory). */
    uploadFile: `${categoryServiceContextPath}/file/upload`,
    downloadFile: `${categoryServiceContextPath}/inspection-org/file/download`,
  },

  /** REGULATION_TYPE - Danh mục QCVN - TCVN */
  regulationType: {
    search: `${categoryServiceContextPath}/regulation-type/search`,
    byGoodsCategory: `${categoryServiceContextPath}/regulation-type/by-goods-category/{goodsCategoryId}`,
    create: `${categoryServiceContextPath}/regulation-type/create`,
    update: `${categoryServiceContextPath}/regulation-type/update`,
    delete: `${categoryServiceContextPath}/regulation-type/delete/{id}`,
    standardTypes: `${categoryServiceContextPath}/regulation-type/standard-types`,
    import: `${categoryServiceContextPath}/regulation-type/import`,
    importTemplate: `${categoryServiceContextPath}/regulation-type/import-template`,
    export: `${categoryServiceContextPath}/regulation-type/export`,
    downloadAttachment: `${categoryServiceContextPath}/regulation-type/attachments/{documentId}/download`,
  },

  /** PRESERVATION_CRITERIA - Danh mục chỉ tiêu sổ bảo quản */
  preservationCriteria: {
    search: `${categoryServiceContextPath}/preservation-criteria/search`,
    create: `${categoryServiceContextPath}/preservation-criteria/create`,
    update: `${categoryServiceContextPath}/preservation-criteria/update`,
    delete: `${categoryServiceContextPath}/preservation-criteria/delete/{id}`,
    import: `${categoryServiceContextPath}/preservation-criteria/import`,
    importTemplate: `${categoryServiceContextPath}/preservation-criteria/import-template`,
    export: `${categoryServiceContextPath}/preservation-criteria/export`,
    /** QCVN/TCVN tự điền theo mặt hàng — GET ?goodsName= | ?goodsId= */
    regulationPreview: `${categoryServiceContextPath}/preservation-criteria/regulation-preview`,
  },

  /** GOODS - Danh mục hàng hóa (hàng DTQG) */
  goods: {
    search: `${categoryServiceContextPath}/goods/search`,
    activeNames: `${categoryServiceContextPath}/goods/active-names`,
    getTree: `${categoryServiceContextPath}/goods/tree`,
    create: `${categoryServiceContextPath}/goods/create`,
    update: `${categoryServiceContextPath}/goods/update`,
    delete: `${categoryServiceContextPath}/goods/delete/{id}`,
    getDetail: `${categoryServiceContextPath}/goods/detail/{id}`,
    getChildren: `${categoryServiceContextPath}/goods/{id}/children`,
    import: `${categoryServiceContextPath}/goods/import`,
    template: `${categoryServiceContextPath}/goods/template`,
    export: `${categoryServiceContextPath}/goods/export`,
    attributes: `${categoryServiceContextPath}/goods-attribute/by-goods/{id}`,
    attributesByGoodsCategory: `${categoryServiceContextPath}/goods-attribute/by-goods-category/{goodsCategoryId}`,
    attributeValues: `${categoryServiceContextPath}/attribute-value/by-goods/{id}`,
    attachmentDownload: `${categoryServiceContextPath}/goods/attachments/{id}/download`,
  },

  /** DOCUMENT - Quản lý tài liệu và upload file */
  document: {
    upload: `${categoryServiceContextPath}/documents/upload`,
    getById: `${categoryServiceContextPath}/documents/{id}`,
    download: `${categoryServiceContextPath}/documents/files/{fileId}/download`,
  },

  /** ITG_ENDPOINT - danh muc Diem ket noi (cua duy nhat cho moi du lieu dong). */
  endpointConfig: {
    search: `${categoryServiceContextPath}/endpoint-config/search`,
    byId: `${categoryServiceContextPath}/endpoint-config/{id}`,
    create: `${categoryServiceContextPath}/endpoint-config/create`,
    update: `${categoryServiceContextPath}/endpoint-config/update`,
    delete: `${categoryServiceContextPath}/endpoint-config/delete/{id}`,
    active: `${categoryServiceContextPath}/endpoint-config/active`,
    usedBy: `${categoryServiceContextPath}/endpoint-config/{id}/used-by`,
    summary: `${categoryServiceContextPath}/endpoint-config/summary`,
  },

  /** MENU_ITEM & MENU_ITEM_PROCESS - danh muc Menu dong. */
  menuItem: {
    search: `${categoryServiceContextPath}/menu-item/search`,
    byId: `${categoryServiceContextPath}/menu-item/{id}`,
    byCode: `${categoryServiceContextPath}/menu-item/by-code/{code}`,
    create: `${categoryServiceContextPath}/menu-item/create`,
    update: `${categoryServiceContextPath}/menu-item/update`,
    delete: `${categoryServiceContextPath}/menu-item/delete/{id}`,
    roots: `${categoryServiceContextPath}/menu-item/roots`,
    /** Mọi mục làm NHÓM CHA được (không mở màn nào) — cây nhiều cấp. */
    parentOptions: `${categoryServiceContextPath}/menu-item/parent-options`,
    /** Cây runtime cho sidebar: chỉ mục đang hiện, kèm tổ hợp quy trình còn hiệu lực. */
    tree: `${categoryServiceContextPath}/menu-item/tree`,
    /** TOÀN BỘ sidebar: cây MENU_ITEM + cây báo cáo (report-service), BE đã lọc quyền. */
    sidebar: `${categoryServiceContextPath}/menu-item/sidebar`,
    summary: `${categoryServiceContextPath}/menu-item/summary`,
  },

  /** DOC_FIELD_KEY — Từ điển trường toàn hệ thống ("Hệ thống → Từ điển trường"). */
  docFieldKey: {
    search: `${categoryServiceContextPath}/doc-field-key/search`,
    byId: `${categoryServiceContextPath}/doc-field-key/{id}`,
    summary: `${categoryServiceContextPath}/doc-field-key/summary`,
    usedBy: `${categoryServiceContextPath}/doc-field-key/{id}/used-by`,
    create: `${categoryServiceContextPath}/doc-field-key/create`,
    update: `${categoryServiceContextPath}/doc-field-key/update`,
    delete: `${categoryServiceContextPath}/doc-field-key/delete/{id}`,
  },

  dossierType: {
    search: `${categoryServiceContextPath}/dossier-type/search`,
    byId: `${categoryServiceContextPath}/dossier-type/{id}`,
    create: `${categoryServiceContextPath}/dossier-type/create`,
    update: `${categoryServiceContextPath}/dossier-type/update`,
    delete: `${categoryServiceContextPath}/dossier-type/delete/{id}`,
    active: `${categoryServiceContextPath}/dossier-type/active`,
    import: `${categoryServiceContextPath}/dossier-type/import`,
    export: `${categoryServiceContextPath}/dossier-type/export`,
  },
  docType: {
    search: `${categoryServiceContextPath}/doc-type/search`,
    tree: `${categoryServiceContextPath}/doc-type/tree`,
    byId: `${categoryServiceContextPath}/doc-type/{id}`,
    byCode: `${categoryServiceContextPath}/doc-type/code/{code}`,
    create: `${categoryServiceContextPath}/doc-type/create`,
    update: `${categoryServiceContextPath}/doc-type/update`,
    delete: `${categoryServiceContextPath}/doc-type/delete/{id}`,
    active: `${categoryServiceContextPath}/doc-type/active`,
    updateConfig: `${categoryServiceContextPath}/doc-type/update-config`,
    copyTargets: `${categoryServiceContextPath}/doc-type/copy-targets/{code}`,
    copyConfig: `${categoryServiceContextPath}/doc-type/copy-config`,
    refreshCache: `${categoryServiceContextPath}/doc-type/refresh-cache`,
    importExcel: `${categoryServiceContextPath}/doc-type/import`,
    exportExcel: `${categoryServiceContextPath}/doc-type/export`,
    downloadTemplate: `${categoryServiceContextPath}/doc-type/template`,
  },
  goodsComponent: {
    tree: `${categoryServiceContextPath}/goods-component/tree?type={type}`,
    search: `${categoryServiceContextPath}/goods-component/search`,
    create: `${categoryServiceContextPath}/goods-component/create`,
    update: `${categoryServiceContextPath}/goods-component/update`,
    delete: `${categoryServiceContextPath}/goods-component/delete/{id}`,
    importTemplate: `${categoryServiceContextPath}/goods-component/import/template?type={type}`,
    import: `${categoryServiceContextPath}/goods-component/import?type={type}`,
  },
  docTemplate: {
    /** Quét các `${...}` trong tệp mẫu .docx trên MinIO (config-engine-service). */
    placeholders: `${configEngineServiceContextPath}/doc-templates/placeholders`,
  },

  strategic: {
    search: `${categoryServiceContextPath}/strategic-management/search`,
    warehouse: `${categoryServiceContextPath}/strategic-management/warehouse`,
    categoryCodes: `${categoryServiceContextPath}/strategic-management/goodsCategory`,
    goodsCategories: `${categoryServiceContextPath}/strategic-management/goods/{categoryCode}`,
    create: `${categoryServiceContextPath}/strategic-management/create`,
    update: `${categoryServiceContextPath}/strategic-management/update`,
    delete: `${categoryServiceContextPath}/strategic-management/delete/{id}`,
    active: `${categoryServiceContextPath}/strategic-management/active`,
    importExcel: `${categoryServiceContextPath}/strategic-management/import`,
    exportExcel: `${categoryServiceContextPath}/strategic-management/export`,
    template: `${categoryServiceContextPath}/strategic-management/template`,
  },
  users: {
    search: `${categoryServiceContextPath}/users/search`,
    byId: `${categoryServiceContextPath}/users/{id}`,
    create: `${categoryServiceContextPath}/users/create`,
    update: `${categoryServiceContextPath}/users/update`,
    delete: `${categoryServiceContextPath}/users/delete/{id}`,
    positions: `${categoryServiceContextPath}/users/sync_position`,
    orgUnits: `${categoryServiceContextPath}/users/sync_org_unit`,
  },
  filesManagement: {
    list: `${categoryServiceContextPath}/file/folders`,
    upload: `${categoryServiceContextPath}/file/folders/upload`,
    download: `${categoryServiceContextPath}/file/download`,
    view: `${categoryServiceContextPath}/file/view`,
  },
  goodsAttribute: {
    search: `${categoryServiceContextPath}/goods-attribute/search`,
    byId: `${categoryServiceContextPath}/goods-attribute/{id}`,
    create: `${categoryServiceContextPath}/goods-attribute/create`,
    update: `${categoryServiceContextPath}/goods-attribute/update`,
    delete: `${categoryServiceContextPath}/goods-attribute/delete/{id}`,
    import: `${categoryServiceContextPath}/goods-attribute/import`,
    export: `${categoryServiceContextPath}/goods-attribute/export`,
    template: `${categoryServiceContextPath}/goods-attribute/template`,
    goodsCategories: `${categoryServiceContextPath}/goods-attribute/goods-categories`,
    uploadFile: `${categoryServiceContextPath}/file/upload`,
    downloadFile: `${categoryServiceContextPath}/goods-attribute/file/download`,
  },
  /**
   * WF_DRAFT — thiết kế quy trình BPMN.
   * Deploy KHÔNG nằm ở đây — nó thuộc khối `bpm` bên dưới (bpm-service, mount qua bpm-client).
   */
  wfDraft: {
    search: `${categoryServiceContextPath}/wf-draft/search`,
    allActive: `${categoryServiceContextPath}/wf-draft/all-active`,
    create: `${categoryServiceContextPath}/wf-draft/create`,
    update: `${categoryServiceContextPath}/wf-draft/update`,
    delete: `${categoryServiceContextPath}/wf-draft/delete/{id}`,
    byProcessKey: `${categoryServiceContextPath}/wf-draft/by-process-key?processKey={processKey}`,
    byId: `${categoryServiceContextPath}/wf-draft/{id}`,
    /** Đồng bộ bản ĐÃ LƯU vào engine + đặt PUBLISHED. Body: `{ processKey, originalKey? }`. */
    deploy: `${categoryServiceContextPath}/wf-draft/deploy`,
  },

  /**
   * Engine BPM (Flowable) — controller do `bpm-client` mount TRONG category-service, nên đường vào
   * vẫn là `/category/api/...`. Không có route gateway riêng trỏ tới bpm-service: engine là dịch vụ
   * nội bộ, chỉ category-service gọi sang.
   */
  bpm: {
    /** Nạp BPMN vào engine (nút "Đồng bộ"). Body: `{ key, name, bpmnXml }`. */
    deploy: `${categoryServiceContextPath}/bpm/deploy`,
    /** Danh sách bản mới nhất của mọi process definition đã deploy. */
    definitions: `${categoryServiceContextPath}/bpm/deploy/definitions`,
    /** Cây bước nghiệp vụ của 1 luồng, dựng từ BPMN đã deploy — runner đọc cái này. */
    flowDefinition: `${categoryServiceContextPath}/bpm/read/flow-definition/{flowId}`,
  },
  /**
   * REPORT_GROUP — nhóm báo cáo (cây phân cấp).
   * `options` trả kèm `parentId` để FE dựng cây; `path` trả đường dẫn tổ tiên cho breadcrumb.
   */
  reportGroup: {
    search: `${reportServiceContextPath}/report-group/search`,
    detail: `${reportServiceContextPath}/report-group/{id}`,
    create: `${reportServiceContextPath}/report-group/create`,
    update: `${reportServiceContextPath}/report-group/update`,
    delete: `${reportServiceContextPath}/report-group/delete/{id}`,
    options: `${reportServiceContextPath}/report-group/options`,
  },

  /** REPORT_CONNECTION — kết nối CSDL nguồn của báo cáo. */
  reportConnection: {
    search: `${reportServiceContextPath}/report-connection/search`,
    detail: `${reportServiceContextPath}/report-connection/{id}`,
    create: `${reportServiceContextPath}/report-connection/create`,
    update: `${reportServiceContextPath}/report-connection/update`,
    delete: `${reportServiceContextPath}/report-connection/delete/{id}`,
    options: `${reportServiceContextPath}/report-connection/options`,
    testConnect: `${reportServiceContextPath}/report-connection/test-connect`,
  },

  /** REPORT_API — nguồn dữ liệu cấp option cho tham số báo cáo. */
  reportApi: {
    search: `${reportServiceContextPath}/report-api/search`,
    detail: `${reportServiceContextPath}/report-api/{id}`,
    create: `${reportServiceContextPath}/report-api/create`,
    update: `${reportServiceContextPath}/report-api/update`,
    delete: `${reportServiceContextPath}/report-api/delete/{id}`,
    options: `${reportServiceContextPath}/report-api/options`,
  },

  /** REPORT_CONFIG — định nghĩa báo cáo. `template` trả nội dung .jrxml (đọc từ kho lưu trữ). */
  reportConfig: {
    search: `${reportServiceContextPath}/report-config/search`,
    detail: `${reportServiceContextPath}/report-config/{id}`,
    template: `${reportServiceContextPath}/report-config/{id}/template`,
    create: `${reportServiceContextPath}/report-config/create`,
    update: `${reportServiceContextPath}/report-config/update`,
    delete: `${reportServiceContextPath}/report-config/delete/{id}`,
    options: `${reportServiceContextPath}/report-config/options`,
    history: `${reportServiceContextPath}/report-config/{id}/history`,
  },

  /** REPORT_TEMPLATE — template biến thể của một báo cáo. */
  reportTemplate: {
    byReport: `${reportServiceContextPath}/report-template/by-report/{rpId}`,
    template: `${reportServiceContextPath}/report-template/{id}/template`,
    create: `${reportServiceContextPath}/report-template/create`,
    update: `${reportServiceContextPath}/report-template/update`,
    delete: `${reportServiceContextPath}/report-template/delete/{id}`,
  },

  /** REPORT_PARAMETER — tham số của báo cáo (sinh form động ở màn Xem/Xuất). */
  reportParameter: {
    byReport: `${reportServiceContextPath}/report-parameter/by-report/{rpId}`,
    detail: `${reportServiceContextPath}/report-parameter/{id}`,
    create: `${reportServiceContextPath}/report-parameter/create`,
    update: `${reportServiceContextPath}/report-parameter/update`,
    delete: `${reportServiceContextPath}/report-parameter/delete/{id}`,
    checkPosition: `${reportServiceContextPath}/report-parameter/check-position`,
    refreshByOptions: `${reportServiceContextPath}/report-parameter/refresh-by-options/{rpId}`,
  },

  /**
   * Thực thi / xuất báo cáo theo MÃ báo cáo.
   * `exportFile` trả BINARY — gọi kèm `{ responseType: 'blob', observe: 'response' }`.
   */
  reportExport: {
    params: `${reportServiceContextPath}/report-export/{code}/params`,
    refreshBy: `${reportServiceContextPath}/report-export/{code}/refresh-by/{paramCode}`,
    online: `${reportServiceContextPath}/report-export/{code}/online`,
    offline: `${reportServiceContextPath}/report-export/{code}/offline?format={format}`,
    exportFile: `${reportServiceContextPath}/report-export/{code}/{format}`,
  },

  /** REPORT_EXPORT_HISTORY — lịch sử xuất nền. `download` trả BINARY. */
  reportHistory: {
    search: `${reportServiceContextPath}/report-history/search`,
    download: `${reportServiceContextPath}/report-history/{id}/download`,
  },

  /** REPORT_INSTANCE — các bản báo cáo đã lập theo cấu hình báo cáo. */
  reportInstance: {
    search: `${reportServiceContextPath}/report-instance/search`,
    detail: `${reportServiceContextPath}/report-instance/{id}`,
    /** Lập bản nháp + sinh PDF chưa ký. Body `{reportConfigId, orgId, orgName, params}`. */
    create: `${reportServiceContextPath}/report-instance/create`,
    regenerate: `${reportServiceContextPath}/report-instance/{id}/regenerate`,
    delete: `${reportServiceContextPath}/report-instance/delete/{id}`,
    submit: `${reportServiceContextPath}/report-instance/{id}/submit`,
    approve: `${reportServiceContextPath}/report-instance/{id}/approve`,
    /** Body `{reason}` — bắt buộc. */
    reject: `${reportServiceContextPath}/report-instance/{id}/reject`,
    /** Hủy bản Đã duyệt. Body `{reason}` — bắt buộc, ≤ 500 ký tự. */
    cancel: `${reportServiceContextPath}/report-instance/{id}/cancel`,
    /** BINARY PDF. `variant=unsigned` (bản chưa ký) | `current` (bản hiện hành). */
    file: `${reportServiceContextPath}/report-instance/{id}/file?variant={variant}`,
    export: `${reportServiceContextPath}/report-instance/{id}/export/{format}`,
  },

  /** Màn Báo cáo chất lượng (gạo nhập kho, thóc nhập kho…) — báo cáo được chỉ ra bằng `reportConfigCode`. */
  qualityReport: {
    units: `${reportServiceContextPath}/quality-report/units`,
    search: `${reportServiceContextPath}/quality-report/search`,
    preview: `${reportServiceContextPath}/quality-report/preview`,
    checkCreate: `${reportServiceContextPath}/quality-report/check-create`,
    create: `${reportServiceContextPath}/quality-report/create`,
    detail: `${reportServiceContextPath}/quality-report/{id}`,
    file: `${reportServiceContextPath}/quality-report/{id}/file`,
    export: `${reportServiceContextPath}/quality-report/{id}/export`,
    delete: `${reportServiceContextPath}/quality-report/delete/{id}`,
    submit: `${reportServiceContextPath}/quality-report/{id}/submit`,
    approve: `${reportServiceContextPath}/quality-report/{id}/approve`,
    reject: `${reportServiceContextPath}/quality-report/{id}/reject`,
    cancel: `${reportServiceContextPath}/quality-report/{id}/cancel`,
  },

  /** Danh mục chức năng của phân hệ báo cáo — `my` là nguồn cho `*cdtnnHasPermission`. */
  reportFunction: {
    list: `${reportServiceContextPath}/report-functions`,
    my: `${reportServiceContextPath}/report-functions/my`,
    /** Cây menu báo cáo (nhóm lồng nhau, lá là báo cáo) ĐÃ lọc theo quyền người gọi. */
    menu: `${reportServiceContextPath}/report-functions/menu`,
  },

  /**
   * WAREHOUSE — quản lý cây danh mục kho.
   */
  warehouse: {
    /** Lấy toàn bộ cây kho. */
    tree: `${categoryServiceContextPath}/warehouse/tree`,

    /** Lấy chi tiết một node theo ID. */
    detail: `${categoryServiceContextPath}/warehouse/{id}`,

    /** Tìm kiếm danh sách phẳng, có phân trang. */
    search: `${categoryServiceContextPath}/warehouse/search`,

    /** Tạo node mới. */
    create: `${categoryServiceContextPath}/warehouse/create`,

    /** Cập nhật node. */
    update: `${categoryServiceContextPath}/warehouse/update`,

    /** Xóa node theo ID. */
    delete: `${categoryServiceContextPath}/warehouse/delete/{id}`,

    attachments: `${categoryServiceContextPath}/warehouse/{id}/attachments`,
    attachmentDownload: `${categoryServiceContextPath}/warehouse/attachments/{id}/download`,
    attachmentDelete: `${categoryServiceContextPath}/warehouse/attachments/{id}`,
    importTemplate: `${categoryServiceContextPath}/warehouse/import/template`,
    importFile: `${categoryServiceContextPath}/warehouse/import`,
    exportFile: `${categoryServiceContextPath}/warehouse/export`,
  },

  /** DATA_PERMISSION_RULE — rule phân quyền dữ liệu theo bảng (row-level). */
  dataPermissionRule: {
    search: `${categoryServiceContextPath}/data-permission-rule/search`,
    byId: `${categoryServiceContextPath}/data-permission-rule/{id}`,
    create: `${categoryServiceContextPath}/data-permission-rule/create`,
    update: `${categoryServiceContextPath}/data-permission-rule/update`,
    delete: `${categoryServiceContextPath}/data-permission-rule/delete/{id}`,
    toggleStatus: `${categoryServiceContextPath}/data-permission-rule/toggle-status/{id}`,
    byEntity: `${categoryServiceContextPath}/data-permission-rule/by-entity/{entityName}`,
    entityTables: `${categoryServiceContextPath}/data-permission-rule/entity-tables`,
    entityColumns: `${categoryServiceContextPath}/data-permission-rule/entity-columns/{entityName}`,
  },

  /** DATA_PERMISSION_ASSIGNMENT — gán rule phân quyền dữ liệu cho GLOBAL/GROUP/USER. */
  dataPermissionAssignment: {
    search: `${categoryServiceContextPath}/data-permission-assignment/search`,
    byId: `${categoryServiceContextPath}/data-permission-assignment/{id}`,
    create: `${categoryServiceContextPath}/data-permission-assignment/create`,
    update: `${categoryServiceContextPath}/data-permission-assignment/update`,
    delete: `${categoryServiceContextPath}/data-permission-assignment/delete/{id}`,
    toggleStatus: `${categoryServiceContextPath}/data-permission-assignment/toggle-status/{id}`,
    availableGroups: `${categoryServiceContextPath}/data-permission-assignment/available-groups`,
  },

  /**
   * QUALITY_CRITERIA_SET / _ITEM — Bộ chỉ tiêu chất lượng, dùng cho 2 màn "Chỉ tiêu chất lượng"
   * (`criteriaGroup` = LUONG_THUC/MUOI/VAT_TU) và "Chỉ tiêu kho" (`criteriaGroup` = KHO).
   *
   * Cùng bảng, cùng endpoint — 2 màn KHÁC nhau ở `criteriaGroup` mà service luôn ép vào filter,
   * nên đừng tách thành 2 bộ URL: đổi đường dẫn một bên là bên kia lệch mà không có lỗi biên dịch.
   */
  qualityCriteriaSet: {
    search: `${inventoryServiceContextPath}/quality-criteria/sets/search`,
    byId: `${inventoryServiceContextPath}/quality-criteria/sets/{id}`,
    create: `${inventoryServiceContextPath}/quality-criteria/sets/create`,
    update: `${inventoryServiceContextPath}/quality-criteria/sets/update`,
    delete: `${inventoryServiceContextPath}/quality-criteria/sets/delete/{id}`,
    /** Danh sách dòng chỉ tiêu của một bộ — panel bung dưới bảng master. */
    items: `${inventoryServiceContextPath}/quality-criteria/sets/{id}/items`,
    /** Bộ đang hiệu lực, dùng cho dropdown ở màn Kiểm tra chất lượng. */
    activeSets: `${inventoryServiceContextPath}/quality-criteria/sets`,
    /** Xuất .xlsx theo ĐÚNG điều kiện lọc đang áp dụng (không phân trang). */
    export: `${inventoryServiceContextPath}/quality-criteria/sets/export`,
    /** Nhập .xlsx — ghi đè theo mã bộ chỉ tiêu. */
    import: `${inventoryServiceContextPath}/quality-criteria/sets/import`,
    /** File .xlsx mẫu của chức năng nhập. */
    importTemplate: `${inventoryServiceContextPath}/quality-criteria/sets/import-template`,
  },

  /**
   * EQUIPMENT_MAINTENANCE — Quản lý bảo hành, bảo dưỡng vật tư thiết bị.
   *
   * Cùng bảng với chứng từ bảo dưỡng của luồng nhập/xuất, tách bằng `DIRECTION`; phân hệ chất lượng
   * ghi `DIRECTION='NONE'` và backend ép cứng nên FE KHÔNG gửi trường này.
   */
  equipmentMaintenance: {
    search: `${inventoryServiceContextPath}/equipment-maintenance/search`,
    byId: `${inventoryServiceContextPath}/equipment-maintenance/{id}`,
    create: `${inventoryServiceContextPath}/equipment-maintenance/create`,
    update: `${inventoryServiceContextPath}/equipment-maintenance/update`,
    delete: `${inventoryServiceContextPath}/equipment-maintenance/delete/{id}`,
    /** Lịch sử bảo hành/sửa chữa của 1 thiết bị (các hồ sơ cùng số serial). */
    serviceLogs: `${inventoryServiceContextPath}/equipment-maintenance/{id}/service-logs`,
    /** Popup "Nhật ký bảo hành" — `?goodsCategoryId=&excludeId=`, dùng được cả khi đang thêm mới. */
    warrantyLogs: `${inventoryServiceContextPath}/equipment-maintenance/warranty-logs`,
    /** Ô "Số hợp đồng" tab Bảo hành — `?keyword=`, mỗi dòng hàng của hợp đồng một bản ghi (SYNC_CONTRACT). */
    warrantyContracts: `${inventoryServiceContextPath}/equipment-maintenance/warranty-contracts`,
    /** Thời hạn BH của hàng tại vị trí kho, đọc tồn kho chi tiết (anh Hà 23/10) — `warehouseId`, `goodsId`, `serialNo`. */
    warrantyStock: `${inventoryServiceContextPath}/equipment-maintenance/warranty-stock`,
    submit: `${inventoryServiceContextPath}/equipment-maintenance/{id}/submit`,
    approve: `${inventoryServiceContextPath}/equipment-maintenance/{id}/approve`,
    reject: `${inventoryServiceContextPath}/equipment-maintenance/{id}/reject`,
    /** "Xuất danh sách" tab Bảo hành — body giống search, không phân trang, trả file .xlsx. */
    export: `${inventoryServiceContextPath}/equipment-maintenance/export`,
    /** "Xuất danh sách" tab Bảo dưỡng — body giống search, không phân trang, trả file .xlsx (7 cột). */
    exportMaintenance: `${inventoryServiceContextPath}/equipment-maintenance/maintenance/export`,
    /** "Xuất Excel" tab Tra cứu thông tin BH (17 cột theo đặc tả tra cứu). */
    exportWarrantyLookup: `${inventoryServiceContextPath}/equipment-maintenance/warranty-lookup/export`,
    /** Thống kê bảo hành cho tab Tra cứu thông tin BH (5 chỉ số KPI). */
    warrantyStatistics: `${inventoryServiceContextPath}/equipment-maintenance/warranty-statistics`,
    /** Đếm số lượng theo từng tab trạng thái bảo hành trên tập đã lọc. */
    warrantyTabCounts: `${inventoryServiceContextPath}/equipment-maintenance/warranty-tab-counts`,
    /** Danh sách nhà cung cấp / đơn vị bảo hành distinct dùng cho combobox lọc. */
    distinctProviders: `${inventoryServiceContextPath}/equipment-maintenance/distinct-providers?serviceType={serviceType}`,
  },

  /**
   * Tra cứu hàng tồn kho (`tra-cuu-hang-ton-kho.md`) — chỉ đọc `STOCK_INVENTORY` / `_DETAIL`.
   * `serials` đếm trang TỪ 1; query string phải khai sẵn trong URL (HttpApiService chỉ thay `{key}`).
   */
  stockInventoryLookup: {
    search: `${inventoryServiceContextPath}/stock-inventory-lookup/search`,
    serials: `${inventoryServiceContextPath}/stock-inventory-lookup/{id}/serials?page={page}&size={size}`,
    /** "Xuất danh sách" — body giống search, không phân trang, trả `tra_cuu_theo_hien_trang.xlsx`. */
    export: `${inventoryServiceContextPath}/stock-inventory-lookup/export`,
  },

  /** PLAN của import-service — chỉ tra cứu (ô "Số kế hoạch" của hồ sơ bảo hành VTTB). */
  importPlan: {
    search: `${importServiceContextPath}/plan/search`,
  },

  /** PRESERVATION_BOOK / _LOG — Sổ theo dõi bảo quản (Mẫu M05-HD). */
  preservationBook: {
    search: `${inventoryServiceContextPath}/preservation-book/search`,
    byId: `${inventoryServiceContextPath}/preservation-book/{id}`,
    create: `${inventoryServiceContextPath}/preservation-book/create`,
    update: `${inventoryServiceContextPath}/preservation-book/update`,
    delete: `${inventoryServiceContextPath}/preservation-book/delete/{id}`,
    /** Ghi chép bảo quản của một sổ — GET để đọc (kèm kết quả từng chỉ tiêu), POST để thêm một lần ghi. */
    logs: `${inventoryServiceContextPath}/preservation-book/{id}/logs`,
    /** Một lần ghi chép — PUT để sửa, DELETE để xóa (chỉ khi bìa Dự thảo). */
    logById: `${inventoryServiceContextPath}/preservation-book/{id}/logs/{logId}`,
    /** Ký số một dòng nhật ký — body `{ pin }`, lưu `DOC_SIGNATURE` (OWNER_TABLE='PRESERVATION_LOG'). */
    signLog: `${inventoryServiceContextPath}/preservation-book/{id}/logs/{logId}/sign`,
    /** Hủy một ghi chép đã ký — body `{ reason }` (đặc tả 12/10). */
    cancelLog: `${inventoryServiceContextPath}/preservation-book/{id}/logs/{logId}/cancel`,
    /** Lưu kết quả xử lý sự cố của 1 dòng nhật ký (đặc tả 21/10). */
    incidentLog: `${inventoryServiceContextPath}/preservation-book/{id}/logs/{logId}/incident`,
    /** Ô "Số hợp đồng" — hợp đồng + từng dòng hàng (BA 14/10, câu 16; thay ô Số quyết định nhập). */
    contracts: `${inventoryServiceContextPath}/preservation-book/contracts`,
    /** Chỉ tiêu nạp vào modal Ghi chép — `?goodsCategoryId=&goodsId=&checkType=`. */
    criteria: `${inventoryServiceContextPath}/preservation-book/criteria`,
    /** Đóng sổ / Mở lại sổ (trạng thái sổ `LOG_STATUS`). */
    close: `${inventoryServiceContextPath}/preservation-book/{id}/close`,
    reopen: `${inventoryServiceContextPath}/preservation-book/{id}/reopen`,
    submit: `${inventoryServiceContextPath}/preservation-book/{id}/submit`,
    approve: `${inventoryServiceContextPath}/preservation-book/{id}/approve`,
    reject: `${inventoryServiceContextPath}/preservation-book/{id}/reject`,
    /** Văn bản M05-HD dạng PDF — `?attachment=true` để tải xuống. Ghép query bằng tay (xem `render()` ở service). */
    render: `${inventoryServiceContextPath}/preservation-book/{id}/render`,
    /** Xem văn bản theo dữ liệu đang nhập trên form (Thêm mới / Chỉnh sửa) — POST body = bìa sổ, không validate, không lưu. */
    preview: `${inventoryServiceContextPath}/preservation-book/preview`,
    /** Popup chọn người ký (4 bước) — chỉ sổ Dự thảo / Từ chối. */
    signerPlan: `${inventoryServiceContextPath}/preservation-book/{id}/signer-plan`,
    signers: `${inventoryServiceContextPath}/preservation-book/{id}/signers`,
    /** Upload file scan văn bản phê duyệt bên ngoài (`DocumentController` của inventory-service). */
    documentUpload: `${inventoryServiceContextPath}/documents/upload`,
    /**
     * Dữ liệu tự điền trang bìa theo nút kho Lô/Ngăn — `?warehouseId=`.
     *
     * ⚠️ 4 ô suy từ khối kho (Loại hàng · Số lượng · Thời gian nhập · Quy cách phẩm chất) hiện
     * LUÔN trả null vì `STOCK_INVENTORY`/`STOCK_MOVEMENT` chưa có dữ liệu trên DEV — form phải
     * cho nhập tay, xem `preservation-book-form-dialog.component.ts`.
     */
    stockInfo: `${inventoryServiceContextPath}/preservation-book/stock-info`,
    /** "Xuất danh sách" — body giống search, không phân trang, trả file .xlsx. */
    export: `${inventoryServiceContextPath}/preservation-book/export`,
    /** Lịch sử biên bản/phiếu của một lô hàng — Bảng cấp 2 màn Tra cứu nhật ký bảo quản. */
    docHistory: `${inventoryServiceContextPath}/preservation-book/{id}/doc-history`,
    /** "Xuất danh sách" màn Tra cứu nhật ký bảo quản — dữ liệu 2 cấp ghép phẳng (15 cột). */
    diaryExport: `${inventoryServiceContextPath}/preservation-book/diary-export`,
    /** "Xuất PDF" màn Tra cứu nhật ký bảo quản — file .pdf theo điều kiện lọc. */
    diaryExportPdf: `${inventoryServiceContextPath}/preservation-book/diary-export-pdf`,
  },

  /**
   * DOCUMENT (inventory-service) — tài liệu đính kèm dùng chung của các màn chất lượng (upload, tải, xóa, gắn vào bản
   * ghi). Màn Tra cứu chứng từ cũ (`search`) đã được thay bằng Quản lý chứng thư — xem `docRegister`.
   */
  qualityDocument: {
    search: `${inventoryServiceContextPath}/documents/search`,
    /** Tạo/cập nhật chứng từ kèm tệp — multipart, KHÔNG đi qua wrapper JSON. */
    upload: `${inventoryServiceContextPath}/documents/upload`,
    byId: `${inventoryServiceContextPath}/documents/{id}`,
    files: `${inventoryServiceContextPath}/documents/{id}/files`,
    /** Tài liệu đã gắn vào một bản ghi nghiệp vụ — lọc theo (objectType, objectId, linkRole). */
    byObject: `${inventoryServiceContextPath}/documents/by-object?objectType={objectType}&objectId={objectId}&role={role}`,
    /** Gắn một document đã upload vào bản ghi nghiệp vụ (DOCUMENT_LINK). */
    link: `${inventoryServiceContextPath}/documents/{id}/link`,
    download: `${inventoryServiceContextPath}/documents/files/{fileId}/download`,
    delete: `${inventoryServiceContextPath}/documents/{id}`,
  },

  /**
   * DOC_REGISTER — màn Quản lý chứng thư (chứng thư giám định, phiếu ATTP và giấy tờ chất lượng khác).
   * Tệp đính kèm KHÔNG đi qua đây: FE upload từng tệp qua `qualityDocument.upload` rồi gửi `documentId` trong
   * `create`/`update`; backend tự gắn / gỡ.
   */
  docRegister: {
    /** Body `{ filter, pagination (page đếm từ 1), sorts }`. */
    search: `${inventoryServiceContextPath}/doc-register/search`,
    /** Chi tiết kèm danh sách tệp đính kèm. */
    byId: `${inventoryServiceContextPath}/doc-register/{id}`,
    create: `${inventoryServiceContextPath}/doc-register/create`,
    update: `${inventoryServiceContextPath}/doc-register/update`,
    /** Xóa MỀM: Hiệu lực → Hết hiệu lực. */
    delete: `${inventoryServiceContextPath}/doc-register/delete/{id}`,
    /** Cây Loại hàng / Tên hàng kèm số chứng thư (số đếm là toàn bộ, không đổi theo bộ lọc). */
    tree: `${inventoryServiceContextPath}/doc-register/tree`,
    /** Trọn bộ nguồn combobox: loại chứng từ, hợp đồng, điểm kho, NCC, tổ chức giám định, loại/tên hàng, gói thầu, chi cục. */
    options: `${inventoryServiceContextPath}/doc-register/options`,
    /** "Xuất danh sách" — body giống search, không phân trang, trả file .xlsx. */
    export: `${inventoryServiceContextPath}/doc-register/export`,
    importTemplate: `${inventoryServiceContextPath}/doc-register/import-template`,
    /** "Nhập từ file" — multipart, field `file` (.xlsx / .xls / .csv). */
    import: `${inventoryServiceContextPath}/doc-register/import`,
  },
  ministryQualityCheck: {
    search: `${inventoryServiceContextPath}/ministry-quality-check/search`,
    byId: `${inventoryServiceContextPath}/ministry-quality-check/{id}`,
    goodsCategories: `${inventoryServiceContextPath}/ministry-quality-check-catalog/goods-categories`,
    goods: `${inventoryServiceContextPath}/ministry-quality-check-catalog/goods`,
    warehouses: `${inventoryServiceContextPath}/ministry-quality-check-catalog/warehouses`,
  },
  /** Tồn kho ban đầu của Bộ/Ngành — inventory-service `OpeningStockController` (`/opening-stock`). */
  ministryOpeningStock: {
    search: `${inventoryServiceContextPath}/opening-stock/search`,
    export: `${inventoryServiceContextPath}/opening-stock/export`,
    template: `${inventoryServiceContextPath}/opening-stock/import-template`,
    import: `${inventoryServiceContextPath}/opening-stock/import`,
    params: `${inventoryServiceContextPath}/opening-stock/params`,
    /** Mọi Bộ/Ngành kèm cây kho của từng Bộ — đọc bỏ qua phân quyền kho (khác `warehouse.tree` của category-service). */
    ministries: `${inventoryServiceContextPath}/opening-stock/ministries`,
    /** Danh mục hàng DTQG của một Bộ (`?ministryId=`) — qua GOODS_CATEGORY_MINISTRY, đúng nguồn kiểm tra khi Lưu. */
    goodsCategories: `${inventoryServiceContextPath}/opening-stock/goods-categories`,
    /** Tên hàng thuộc một Danh mục hàng DTQG (`?goodsCategoryId=`). */
    goods: `${inventoryServiceContextPath}/opening-stock/goods`,
    /** Kho dự trữ (phẳng) của một Bộ, ánh xạ theo Danh mục / Tên hàng (`?ministryId=&goodsCategoryId=&goodsId=`). */
    warehouses: `${inventoryServiceContextPath}/opening-stock/warehouses`,
    byId: `${inventoryServiceContextPath}/opening-stock/{id}`,
    create: `${inventoryServiceContextPath}/opening-stock/create`,
    update: `${inventoryServiceContextPath}/opening-stock/update`,
    delete: `${inventoryServiceContextPath}/opening-stock/delete/{id}`,
  },
  ministryImport: {
    /** Body `{ filter, pagination (page đếm từ 1), sorts }`. */
    search: `${inventoryServiceContextPath}/ministry-import/search`,
    create: `${inventoryServiceContextPath}/ministry-import`,
    byId: `${inventoryServiceContextPath}/ministry-import/{id}`,
    export: `${inventoryServiceContextPath}/ministry-import/export`,
    template: `${inventoryServiceContextPath}/ministry-import/template`,
    /** multipart, part `file`. */
    importFile: `${inventoryServiceContextPath}/ministry-import/import`,
  },
  ministryExport: {
    /** Body `{ filter, pagination (page đếm từ 1), sorts }`. */
    search: `${inventoryServiceContextPath}/ministry-export/search`,
    create: `${inventoryServiceContextPath}/ministry-export`,
    byId: `${inventoryServiceContextPath}/ministry-export/{id}`,
    export: `${inventoryServiceContextPath}/ministry-export/export`,
    template: `${inventoryServiceContextPath}/ministry-export/template`,
    /** multipart, part `file`. */
    importFile: `${inventoryServiceContextPath}/ministry-export/import`,
  },
  ministryCatalog: {
    ministries: `${inventoryServiceContextPath}/ministry-catalog/ministries`,
    methods: `${inventoryServiceContextPath}/ministry-catalog/methods`,
    categories: `${inventoryServiceContextPath}/ministry-catalog/categories`,
    goods: `${inventoryServiceContextPath}/ministry-catalog/goods`,
    warehouses: `${inventoryServiceContextPath}/ministry-catalog/warehouses`,
    params: `${inventoryServiceContextPath}/ministry-catalog/params`,
  },

  /**
   * Hộp thư thông báo cá nhân (kênh WEB). Từ 14/10/2026 hộp thư theo ỨNG DỤNG: bắt buộc `appCode` của app WEB
   * khai ở màn "Ứng dụng nhận thông báo" — chỉ hiện thông báo thuộc phân hệ app đó phục vụ, link ghép địa chỉ
   * gốc của app. `HttpApiService` không tự nối query string nên ghép thẳng vào URL.
   */
  notification: {
    inboxSearch: `${notifyServiceContextPath}/inbox/search?appCode=${NOTIFY_WEB_APP_CODE}`,
    unreadCount: `${notifyServiceContextPath}/inbox/unread-count?appCode=${NOTIFY_WEB_APP_CODE}`,
    markRead: `${notifyServiceContextPath}/inbox/{id}/read`,
  },

  /** Màn "Việc của tôi" (trang chủ `/`) — chờ duyệt + đã thực hiện, gồm chứng từ lẫn báo cáo. */
  myWork: {
    summary: `${configEngineServiceContextPath}/my-work/summary`,
  },

  /** JobRunr - quản lý cây nhóm và cấu hình tiến trình. */
  jobrunr: {
    process: {
      list: '/jobrunr/api/thread-management/get-by-group-id',
      listByGroup: '/jobrunr/api/thread-management/get-by-group-id/{id}',
      activeApps: '/jobrunr/api/thread-management/app/get-active',
      groupTree: '/jobrunr/api/thread-management/group/get-tree',
      groupSave: '/jobrunr/api/thread-management/group/save',
      groupDelete: '/jobrunr/api/thread-management/group/delete/{id}',
      create: '/jobrunr/api/thread-management/create',
      update: '/jobrunr/api/thread-management/update',
      delete: '/jobrunr/api/thread-management/delete/{id}',
    },
  },

  /**
   * Ký số SIM (ĐT "Tích hợp Ký số SIM VGCA"). `proxy` chuyển tiếp nguyên văn tới API ký số (`/signer-profile`,
   * `/signature-templates`, `/transactions`…); `base.*` là gốc API từng luồng — thêm `/{id}/sim-sign/document|save`.
   */
  simSign: {
    config: `${configEngineServiceContextPath}/sim-sign/config`,
    proxy: `${configEngineServiceContextPath}/sim-sign/proxy`,
    base: {
      businessMinutes: `${configEngineServiceContextPath}/business-minutes`,
      reportInstance: `${reportServiceContextPath}/report-instance`,
      qualityReport: `${reportServiceContextPath}/quality-report`,
      preservationBook: `${inventoryServiceContextPath}/preservation-book`,
    },
  },
};
