/**
 * Bổ sung khóa i18n của phân hệ Quản lý chất lượng hàng vào `vi.json` / `en.json` của app dtnn.
 *
 * Chỉ THÊM khóa còn thiếu, không ghi đè khóa đã có — chạy lại nhiều lần vẫn an toàn.
 * Script dùng một lần khi dựng phân hệ; giữ lại trong repo để lần bổ sung khóa sau có mẫu.
 *
 * Chạy: `node scripts/add-quality-i18n.mjs` từ thư mục `fe-angular`.
 */
import { readFileSync, writeFileSync } from 'node:fs';

const VI = {
  qualityCriteria: {
    title: 'Quản lý chỉ tiêu chất lượng',
    warehouseTitle: 'Quản lý chỉ tiêu kho',
    column: {
      criteriaCode: 'Mã bộ chỉ tiêu',
      criteriaSetName: 'Tên bộ chỉ tiêu',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      preservationMethods: 'Hình thức bảo quản',
      applyScope: 'Điều kiện áp dụng',
      effectiveDate: 'Ngày hiệu lực',
      expiryDate: 'Ngày hết hiệu lực',
      legalDoc: 'Văn bản pháp lý',
      updatedBy: 'Người cập nhật',
      sectionTitle: 'Loại chỉ tiêu',
      itemCode: 'Mã chỉ tiêu',
      itemName: 'Tên chỉ tiêu',
      requirement: 'Yêu cầu',
      uom: 'Đơn vị',
      testMethod: 'Tiêu chuẩn áp dụng',
    },
    field: {
      criteriaCode: 'Mã bộ chỉ tiêu',
      criteriaCodePlaceholder: 'Nhập mã bộ chỉ tiêu',
      criteriaSetName: 'Tên bộ chỉ tiêu',
      criteriaSetNamePlaceholder: 'Nhập tên bộ chỉ tiêu',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      preservationMethods: 'Hình thức bảo quản',
      effectiveDate: 'Ngày hiệu lực',
      expiryDate: 'Ngày hết hiệu lực',
      status: 'Trạng thái',
      applyScope: 'Điều kiện áp dụng',
      riceType: 'Loại hạt',
      brokenRate: 'Tỉ lệ tấm',
      legalDoc: 'Văn bản pháp lý',
      legalDocPlaceholder: 'Nhập tên văn bản pháp lý tương ứng với bộ chỉ tiêu',
      note: 'Ghi chú',
      sectionTitle: 'Loại chỉ tiêu',
      itemCode: 'Mã chỉ tiêu',
      itemCodePlaceholder: 'Nhập mã chỉ tiêu',
      itemName: 'Tên chỉ tiêu',
      itemNamePlaceholder: 'Nhập tên chỉ tiêu',
      requirement: 'Yêu cầu',
      requirementPlaceholder: 'VD: ≤ 14 · Màu tự nhiên đặc trưng của gạo',
      uom: 'Đơn vị',
      uomPlaceholder: 'VD: %, ‰, N, Kg',
      testMethod: 'Tiêu chuẩn áp dụng',
      testMethodPlaceholder: 'Chọn hoặc nhập tiêu chuẩn áp dụng (VD: Cảm quan)',
    },
    form: {
      addTitle: 'Thêm mới bộ chỉ tiêu chất lượng',
      editTitle: 'Cập nhật bộ chỉ tiêu chất lượng',
      viewTitle: 'Chi tiết bộ chỉ tiêu chất lượng',
      copyTitle: 'Sao chép bộ chỉ tiêu chất lượng',
    },
    warehouseForm: {
      addTitle: 'Thêm mới bộ chỉ tiêu kho',
      editTitle: 'Cập nhật bộ chỉ tiêu kho',
      viewTitle: 'Chi tiết bộ chỉ tiêu kho',
      copyTitle: 'Sao chép bộ chỉ tiêu kho',
    },
    itemForm: {
      addTitle: 'Thêm chỉ tiêu',
      editTitle: 'Cập nhật chỉ tiêu',
      viewTitle: 'Chi tiết chỉ tiêu',
    },
    items: { title: 'Danh sách chỉ tiêu' },
    filter: {
      quickPlaceholder: 'Tìm kiếm mã chỉ tiêu hoặc tên chỉ tiêu',
      showAdvanced: 'Lọc nâng cao',
      hideAdvanced: 'Ẩn lọc nâng cao',
    },
    message: {
      createSuccess: 'Thêm mới bộ chỉ tiêu thành công',
      updateSuccess: 'Cập nhật bộ chỉ tiêu thành công',
      deleteTitle: 'Xóa bản ghi',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa bộ chỉ tiêu {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} bộ chỉ tiêu đã chọn không?',
      deleteSuccess: 'Xóa thành công',
      deleteItemTitle: 'Xóa chỉ tiêu',
      deleteItemConfirm: 'Bạn có chắc chắn muốn xóa chỉ tiêu {{name}} không?',
      saveItemsSuccess: 'Lưu danh sách chỉ tiêu thành công',
    },
  },

  qualityMaintenance: {
    title: 'Quản lý bảo hành bảo dưỡng',
    column: {
      docNoBh: 'Số KH',
      docNoBd: 'Số phiếu BD',
      dispatchNo: 'Số lệnh',
      goodsCategory: 'Loại vật tư thiết bị',
      goodsName: 'Tên hàng',
      equipmentCode: 'Mã thiết bị',
      serialNo: 'Số serial',
      siteName: 'Điểm kho',
      binName: 'Ngăn/lô',
      importDate: 'Ngày nhập',
      warrantyStartDate: 'Ngày bắt đầu BH',
      warrantyEndDate: 'Ngày hết BH',
      warrantyMonths: 'Thời hạn BH',
      daysLeft: 'Số ngày còn lại',
      partnerOrg: 'Nhà cung cấp',
      managingOrg: 'Hãng',
      providerOrg: 'Đơn vị bảo hành',
      lastServiceDate: 'Lần BH gần nhất',
      serviceCount: 'Số lần BH',
      warrantyState: 'Trạng thái bảo hành',
      maintenanceCycle: 'Chu kỳ BD',
      lastMaintenanceDate: 'Ngày BD gần nhất',
      nextMaintenanceDate: 'Ngày BD kế tiếp',
      serviceDate: 'Ngày thực hiện',
      serviceContent: 'Nội dung bảo hành/Sửa chữa',
      performedBy: 'Đơn vị thực hiện',
      acceptanceResult: 'Kết quả nghiệm thu',
      note: 'Ghi chú',
    },
    field: {
      docNoBh: 'Số kế hoạch',
      docNoBd: 'Số phiếu bảo dưỡng',
      dispatchNo: 'Số lệnh',
      goodsCategory: 'Loại vật tư thiết bị',
      goodsName: 'Tên hàng',
      equipmentCode: 'Mã thiết bị',
      serialNo: 'Số serial',
      warehouse: 'Điểm kho / Ngăn, lô',
      importDate: 'Ngày nhập',
      warrantyMonths: 'Thời hạn bảo hành (tháng)',
      warrantyStartDate: 'Ngày bắt đầu BH',
      warrantyEndDate: 'Ngày hết hạn BH',
      warrantyType: 'Loại bảo hành',
      warrantyState: 'Trạng thái bảo hành',
      partnerOrg: 'Nhà cung cấp',
      managingOrg: 'Hãng sản xuất',
      providerOrg: 'Đơn vị bảo hành',
      providerAddress: 'Địa chỉ',
      defectDesc: 'Mô tả lỗi',
      resultDesc: 'Kết quả xử lý',
      serviceFromDate: 'BH từ ngày',
      serviceToDate: 'BH đến ngày',
      maintenanceCycle: 'Chu kỳ bảo dưỡng (tháng)',
      lastMaintenanceDate: 'Ngày BD gần nhất',
      nextMaintenanceDate: 'Ngày BD kế tiếp',
      acceptanceResult: 'Kết quả nghiệm thu',
    },
    section: {
      equipment: 'Thông tin thiết bị',
      warranty: 'Thông tin bảo hành',
      maintenance: 'Thông tin bảo dưỡng',
      providers: 'Đơn vị bảo hành',
    },
    providers: { addHint: 'Bấm Thêm mới để khai đơn vị bảo hành' },
    logs: { title: 'Lịch sử bảo hành / sửa chữa' },
    form: {
      addTitle: 'Thêm mới hồ sơ',
      editTitle: 'Cập nhật hồ sơ',
      viewTitle: 'Chi tiết hồ sơ',
    },
    filter: { showAdvanced: 'Lọc nâng cao', hideAdvanced: 'Ẩn lọc nâng cao' },
    message: {
      createSuccess: 'Thêm mới thành công',
      updateSuccess: 'Cập nhật thành công',
      deleteTitle: 'Xóa bản ghi',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa hồ sơ {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} bản ghi đã chọn không?',
      deleteSuccess: 'Xóa thành công',
    },
  },

  qualityDocLookup: {
    title: 'Tra cứu chứng từ',
    column: {
      docNo: 'Số chứng từ',
      docDate: 'Ngày chứng từ',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      supplierName: 'Đơn vị cung cấp',
      files: 'Tệp đính kèm',
      createdBy: 'Người tạo',
      createdAt: 'Ngày tạo',
    },
    field: {
      docNo: 'Số chứng từ',
      docDate: 'Ngày chứng từ',
      docDateFrom: 'Ngày chứng từ (từ)',
      docDateTo: 'Ngày chứng từ (đến)',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      supplierName: 'Đơn vị cung cấp',
      description: 'Mô tả',
      files: 'Tệp đính kèm',
    },
    form: {
      addTitle: 'Thêm mới chứng từ',
      editTitle: 'Cập nhật chứng từ',
      viewTitle: 'Chi tiết chứng từ',
      chooseFile: 'Chọn tệp',
      fileRequired: 'Vui lòng đính kèm ít nhất một tệp',
    },
    filter: {
      quickPlaceholder: 'Tìm kiếm theo số chứng từ',
      showAdvanced: 'Lọc nâng cao',
      hideAdvanced: 'Ẩn lọc nâng cao',
      pickCategoryFirst: 'Chọn Loại hàng trước',
    },
    message: {
      createSuccess: 'Thêm mới chứng từ thành công',
      updateSuccess: 'Cập nhật chứng từ thành công',
      deleteTitle: 'Xóa chứng từ',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa chứng từ {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} chứng từ đã chọn không?',
      deleteSuccess: 'Xóa thành công',
    },
  },

  qualityWarehouseInspection: {
    title: 'Quy trình kiểm tra kho',
    column: {
      docNo: 'Số biên bản',
      decisionNo: 'Số quyết định nhập',
      contractNo: 'Số hợp đồng',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      branchName: 'Chi cục',
      siteName: 'Điểm kho',
      buildingName: 'Kho',
      compartmentName: 'Ngăn kho',
      lotName: 'Lô',
      inspectionDate: 'Ngày kiểm tra',
      createdDate: 'Ngày tạo biên bản',
      warehouseType: 'Loại hình kho',
      keeper: 'Thủ kho phụ trách',
      result: 'Kết quả',
      fullName: 'Họ tên',
      position: 'Chức vụ',
      orgUnit: 'Đơn vị',
      criterionType: 'Loại tiêu chí',
      criterionName: 'Tiêu chí kiểm tra kho',
      requirement: 'Yêu cầu kho',
      standard: 'Quy chuẩn',
      criterionResult: 'Kết quả',
      costContent: 'Nội dung công việc bảo quản',
      uom: 'Đơn vị',
      qty: 'Số lượng',
      unitPrice: 'Đơn giá (đ)',
      amount: 'Thành tiền (đ)',
      prevYearQty: 'SL năm trước',
      prevYearAmount: 'Tiền năm trước (đ)',
      total: 'Tổng cộng',
      note: 'Ghi chú',
    },
    field: {
      docNo: 'Số biên bản',
      decisionNo: 'Số quyết định nhập',
      contractNo: 'Số hợp đồng',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng hóa',
      warehouse: 'Điểm kho / Ngăn, lô',
      keeper: 'Thủ kho phụ trách',
      result: 'Kết quả kiểm tra',
      conclusion: 'Kết luận',
    },
    section: {
      general: 'Thông tin chung',
      members: 'Thành phần đoàn kiểm tra',
      criteria: 'Tiêu chí kiểm tra kho',
      costs: 'Nội dung công việc bảo quản',
    },
    form: {
      addTitle: 'Lập biên bản',
      editTitle: 'Cập nhật biên bản',
      viewTitle: 'Chi tiết biên bản',
    },
    filter: { showAdvanced: 'Lọc nâng cao', hideAdvanced: 'Ẩn lọc nâng cao' },
    message: {
      createSuccess: 'Lập biên bản thành công',
      updateSuccess: 'Cập nhật biên bản thành công',
      deleteTitle: 'Xóa biên bản',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa biên bản {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} biên bản đã chọn không?',
      deleteSuccess: 'Xóa thành công',
    },
  },

  qualityPreservationBook: {
    title: 'Sổ theo dõi bảo quản',
    column: {
      bookNo: 'Số sổ',
      goodsName: 'Tên hàng',
      siteName: 'Điểm kho',
      binName: 'Ngăn/lô',
      qty: 'Số lượng',
      uom: 'Đơn vị',
      importFromDate: 'Nhập từ ngày',
      importToDate: 'Nhập đến ngày',
      keeper: 'Thủ kho',
      logDate: 'Ngày kiểm tra',
      performer: 'Người thực hiện',
      taskType: 'Loại công việc',
      logContent: 'Nội dung kiểm tra',
      logResult: 'Ghi chú & Cảnh báo',
    },
    field: {
      bookNo: 'Số sổ',
      bookNoAuto: 'Tự sinh theo vị trí lưu kho',
      warehouse: 'Điểm kho / Kho / Lô, ngăn',
      goodsCategory: 'Loại hàng',
      goodsName: 'Tên hàng',
      keeper: 'Thủ kho',
      qty: 'Số lượng',
      uom: 'Đơn vị tính',
      importFrom: 'Thời gian nhập từ',
      importTo: 'Thời gian nhập đến',
      qualitySpec: 'Quy cách chất lượng',
      preservationMethod: 'Phương thức bảo quản',
      note: 'Ghi chú',
    },
    logs: { title: 'Nhật ký bảo quản' },
    form: {
      addTitle: 'Lập sổ theo dõi bảo quản',
      editTitle: 'Cập nhật sổ theo dõi bảo quản',
      viewTitle: 'Chi tiết sổ theo dõi bảo quản',
    },
    logForm: {
      addTitle: 'Thêm nhật ký bảo quản',
      editTitle: 'Cập nhật nhật ký bảo quản',
      viewTitle: 'Chi tiết nhật ký bảo quản',
      taskTypePlaceholder: 'VD: Thông gió, Phun thuốc, Kiểm tra định kỳ',
    },
    filter: {
      quickPlaceholder: 'Tìm kiếm theo số sổ, tên hàng',
      showAdvanced: 'Lọc nâng cao',
      hideAdvanced: 'Ẩn lọc nâng cao',
    },
    message: {
      createSuccess: 'Lập sổ thành công',
      updateSuccess: 'Cập nhật sổ thành công',
      deleteTitle: 'Xóa sổ theo dõi',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa sổ {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} sổ đã chọn không?',
      deleteSuccess: 'Xóa thành công',
      deleteLogTitle: 'Xóa nhật ký',
      deleteLogConfirm: 'Bạn có chắc chắn muốn xóa dòng nhật ký này không?',
      saveLogsSuccess: 'Lưu nhật ký bảo quản thành công',
    },
  },

  qualityInspection: {
    title: 'Kiểm tra chất lượng',
    field: {
      goodsCategory: 'Loại hàng',
      warehouse: 'Điểm kho / Ngăn, lô',
      fromDate: 'Từ ngày',
      toDate: 'Đến ngày',
    },
    form: {
      addTitle: 'Lập chứng từ',
      editTitle: 'Cập nhật chứng từ',
      viewTitle: 'Chi tiết chứng từ',
      lines: 'Chi tiết',
    },
    filter: {
      quickPlaceholder: 'Tìm kiếm theo số chứng từ',
      showAdvanced: 'Lọc nâng cao',
      hideAdvanced: 'Ẩn lọc nâng cao',
    },
    message: {
      createSuccess: 'Lập chứng từ thành công',
      updateSuccess: 'Cập nhật chứng từ thành công',
      deleteTitle: 'Xóa chứng từ',
      deleteConfirm: 'Bạn có chắc chắn muốn xóa chứng từ {{name}} không?',
      bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {{count}} chứng từ đã chọn không?',
      deleteSuccess: 'Xóa thành công',
    },
  },
};

/** Nhãn EN: chỉ tiêu đề màn; phần còn lại để ngx-translate rơi về VI. */
const EN = {
  qualityCriteria: { title: 'Quality criteria sets', warehouseTitle: 'Warehouse criteria sets' },
  qualityMaintenance: { title: 'Warranty & maintenance' },
  qualityDocLookup: { title: 'Document lookup' },
  qualityWarehouseInspection: { title: 'Warehouse inspection process' },
  qualityPreservationBook: { title: 'Preservation logbook' },
  qualityInspection: { title: 'Quality inspection' },
};

/** `from`/`to` dùng cho nhãn khoảng ngày của bộ lọc. */
const COMMON_VI = { from: 'từ', to: 'đến' };
const COMMON_EN = { from: 'from', to: 'to' };

/** Chép khóa THIẾU từ `source` sang `target`; khóa đã có giữ nguyên. */
function deepFill(target, source) {
  for (const [key, value] of Object.entries(source)) {
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      if (!target[key] || typeof target[key] !== 'object') {
        target[key] = {};
      }
      deepFill(target[key], value);
    } else if (target[key] === undefined) {
      target[key] = value;
    }
  }
}

function patch(path, common, namespaces) {
  const json = JSON.parse(readFileSync(path, 'utf8'));
  if (!json.common) {
    json.common = {};
  }
  deepFill(json.common, common);
  deepFill(json, namespaces);
  writeFileSync(path, `${JSON.stringify(json, null, 2)}\n`, 'utf8');
  return Object.keys(json).filter((key) => key.startsWith('quality'));
}

const base = 'projects/dtnn/public/translate';
console.log('vi:', patch(`${base}/vi.json`, COMMON_VI, VI).join(', '));
console.log('en:', patch(`${base}/en.json`, COMMON_EN, EN).join(', '));
