import { formatDate } from '@utils/format-date';
import type { MaintenanceRecord } from '../../dto/maintenance.dto';

export interface WarrantyPrintParams {
  item: MaintenanceRecord;
  serviceLogs?: MaintenanceRecord[];
  composedEquipmentName: string;
  displayCode: string;
  warrantyTypeLabel?: (type?: string | null) => string;
}

/**
 * Escape an toàn các ký tự HTML đặc biệt để tránh lỗi hiển thị trong bản in.
 */
function escapeHtml(val?: string | number | null): string {
  if (val == null || val === '') {
    return '—';
  }
  return String(val)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;');
}

function displayDate(value?: string | null): string {
  return formatDate(value, false) || '—';
}

/**
 * Xây dựng toàn bộ mã HTML của Phiếu bảo hành vật tư thiết bị
 * tuân thủ Nghị định 30/2020/NĐ-CP về thể thức văn bản hành chính:
 * - Khổ A4 portrait, phông Times New Roman
 * - Quốc hiệu, đơn vị chủ quản, tiêu đề phiếu
 * - Phần I: Thông tin thiết bị / vật tư
 * - Phần II: Thông tin bảo hành chi tiết
 * - Phần III: Lịch sử bảo hành / sửa chữa
 * - Chữ ký 3 bên: Đơn vị bảo hành, Cán bộ kỹ thuật/Thủ kho, Thủ trưởng đơn vị
 */
export function buildWarrantyPrintHtml(params: WarrantyPrintParams): string {
  const { item, serviceLogs = [], composedEquipmentName, displayCode, warrantyTypeLabel } = params;

  const typeLabel = warrantyTypeLabel ? warrantyTypeLabel(item.warrantyType) : (item.warrantyType || '—');
  const now = new Date();
  const dateFooter = `Ngày ${now.getDate()} tháng ${now.getMonth() + 1} năm ${now.getFullYear()}`;
  const code = displayCode || item.equipmentCode || item.serialNo || '';

  const logsHtml = serviceLogs.length
    ? serviceLogs
        .map(
          (log, idx) => `
        <tr>
          <td style="text-align:center;">${idx + 1}</td>
          <td style="text-align:center;">${escapeHtml(displayDate(log.serviceFromDate || log.docDate))}</td>
          <td>${escapeHtml(log.resultDesc || log.defectDesc || log.note || '—')}</td>
          <td>${escapeHtml(log.providerOrg || '—')}</td>
          <td style="text-align:center;">${escapeHtml(log.acceptanceResult || '—')}</td>
        </tr>
      `,
        )
        .join('')
    : `<tr><td colspan="5" style="text-align:center;font-style:italic;">Chưa có lịch sử bảo hành, sửa chữa</td></tr>`;

  return `<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="utf-8">
  <title>Phiếu bảo hành - ${escapeHtml(code)}</title>
  <style>
    @page {
      size: A4 portrait;
      margin: 15mm 20mm;
    }
    * { box-sizing: border-box; }
    body {
      font-family: 'Times New Roman', Times, serif;
      font-size: 13pt;
      line-height: 1.45;
      color: #000;
      background: #fff;
      margin: 0;
      padding: 0;
    }
    .header-table {
      width: 100%;
      border-collapse: collapse;
      margin-bottom: 20px;
    }
    .header-table td {
      vertical-align: top;
      border: none;
      padding: 0 4px;
    }
    .header-left {
      width: 45%;
      text-align: center;
      font-weight: bold;
    }
    .header-right {
      width: 55%;
      text-align: center;
      font-weight: bold;
    }
    .header-line {
      display: inline-block;
      width: 120px;
      border-bottom: 1px solid #000;
      margin-top: 4px;
    }
    .title-section {
      text-align: center;
      margin: 20px 0 25px;
    }
    .title-section h1 {
      font-size: 16pt;
      font-weight: bold;
      text-transform: uppercase;
      margin: 0 0 6px;
    }
    .title-section .doc-no {
      font-size: 12pt;
      font-style: italic;
    }
    .section-heading {
      font-size: 13pt;
      font-weight: bold;
      text-transform: uppercase;
      margin: 18px 0 8px;
      border-bottom: 1px solid #000;
      padding-bottom: 2px;
    }
    .info-table {
      width: 100%;
      border-collapse: collapse;
      margin-bottom: 10px;
    }
    .info-table td {
      padding: 4px 6px;
      vertical-align: top;
      font-size: 12pt;
      border: none;
    }
    .info-table-2col td.col-label {
      width: 22%;
      font-weight: bold;
    }
    .info-table-2col td.col-val {
      width: 28%;
    }
    .data-table {
      width: 100%;
      border-collapse: collapse;
      margin: 10px 0 15px;
    }
    .data-table th, .data-table td {
      border: 1px solid #000;
      padding: 6px 8px;
      font-size: 11pt;
    }
    .data-table th {
      background-color: #f5f5f5;
      font-weight: bold;
      text-align: center;
    }
    .signature-wrap {
      width: 100%;
      border-collapse: collapse;
      margin-top: 25px;
      page-break-inside: avoid;
    }
    .signature-wrap td {
      vertical-align: top;
      text-align: center;
      border: none;
      width: 33.33%;
      font-size: 12pt;
    }
    .sign-title {
      font-weight: bold;
      text-transform: uppercase;
      margin-bottom: 4px;
    }
    .sign-hint {
      font-style: italic;
      font-size: 11pt;
      color: #333;
    }
    .sign-space {
      height: 75px;
    }
    @media print {
      body {
        -webkit-print-color-adjust: exact;
        print-color-adjust: exact;
      }
    }
  </style>
</head>
<body>
  <table class="header-table">
    <tr>
      <td class="header-left">
        <div>TỔNG CỤC DỰ TRỮ NHÀ NƯỚC</div>
        <div style="font-weight: normal; font-size: 11pt;">${escapeHtml(item.managingOrg || 'CỤC DỰ TRỮ NHÀ NƯỚC')}</div>
        <div class="header-line"></div>
      </td>
      <td class="header-right">
        <div>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</div>
        <div style="font-size: 12pt;">Độc lập - Tự do - Hạnh phúc</div>
        <div class="header-line"></div>
      </td>
    </tr>
  </table>

  <div class="title-section">
    <h1>PHIẾU BẢO HÀNH VẬT TƯ, THIẾT BỊ</h1>
    <div class="doc-no">Mã thiết bị / Serial: <strong>${escapeHtml(code)}</strong></div>
  </div>

  <div class="section-heading">I. THÔNG TIN THIẾT BỊ / VẬT TƯ</div>
  <table class="info-table info-table-2col">
    <tr>
      <td class="col-label">Tên thiết bị:</td>
      <td class="col-val" colspan="3"><strong>${escapeHtml(composedEquipmentName)}</strong></td>
    </tr>
    <tr>
      <td class="col-label">Mã thiết bị:</td>
      <td class="col-val">${escapeHtml(item.equipmentCode)}</td>
      <td class="col-label">Số Serial:</td>
      <td class="col-val">${escapeHtml(item.serialNo)}</td>
    </tr>
    <tr>
      <td class="col-label">Loại thiết bị:</td>
      <td class="col-val">${escapeHtml(item.equipmentTypeName || item.goodsCategoryName)}</td>
      <td class="col-label">Hãng sản xuất:</td>
      <td class="col-val">${escapeHtml(item.manufacturer)}</td>
    </tr>
    <tr>
      <td class="col-label">Năm sản xuất:</td>
      <td class="col-val">${escapeHtml(item.manufactureYear)}</td>
      <td class="col-label">Xuất xứ:</td>
      <td class="col-val">${escapeHtml(item.origin)}</td>
    </tr>
    <tr>
      <td class="col-label">Nhà cung cấp:</td>
      <td class="col-val">${escapeHtml(item.partnerOrg)}</td>
      <td class="col-label">Đơn vị quản lý:</td>
      <td class="col-val">${escapeHtml(item.managingOrg)}</td>
    </tr>
  </table>

  <div class="section-heading">II. THÔNG TIN BẢO HÀNH CHI TIẾT</div>
  <table class="info-table info-table-2col">
    <tr>
      <td class="col-label">Hình thức bảo hành:</td>
      <td class="col-val">${escapeHtml(item.warrantyForm)}</td>
      <td class="col-label">Loại bảo hành:</td>
      <td class="col-val">${escapeHtml(typeLabel)}</td>
    </tr>
    <tr>
      <td class="col-label">Thời hạn bảo hành:</td>
      <td class="col-val">${item.warrantyMonths ? escapeHtml(`${item.warrantyMonths} tháng`) : '—'}</td>
      <td class="col-label">Thời gian bảo hành:</td>
      <td class="col-val">${escapeHtml(displayDate(item.warrantyStartDate))} – ${escapeHtml(displayDate(item.warrantyEndDate))}</td>
    </tr>
    <tr>
      <td class="col-label">Đơn vị bảo hành:</td>
      <td class="col-val">${escapeHtml(item.providerOrg)}</td>
      <td class="col-label">Địa chỉ bảo hành:</td>
      <td class="col-val">${escapeHtml(item.providerAddress)}</td>
    </tr>
    <tr>
      <td class="col-label">Điều kiện / Cam kết:</td>
      <td class="col-val" colspan="3">${escapeHtml(item.warrantyCondition)}</td>
    </tr>
    <tr>
      <td class="col-label">Mô tả sự cố / lỗi:</td>
      <td class="col-val" colspan="3">${escapeHtml(item.defectDesc)}</td>
    </tr>
    <tr>
      <td class="col-label">Kết quả xử lý:</td>
      <td class="col-val" colspan="3">${escapeHtml(item.resultDesc)}</td>
    </tr>
    <tr>
      <td class="col-label">Ghi chú:</td>
      <td class="col-val" colspan="3">${escapeHtml(item.note)}</td>
    </tr>
  </table>

  <div class="section-heading">III. LỊCH SỬ BẢO HÀNH / SỬA CHỮA</div>
  <table class="data-table">
    <thead>
      <tr>
        <th style="width: 8%;">STT</th>
        <th style="width: 18%;">Ngày thực hiện</th>
        <th style="width: 36%;">Nội dung bảo hành / sửa chữa</th>
        <th style="width: 20%;">Đơn vị thực hiện</th>
        <th style="width: 18%;">Kết quả nghiệm thu</th>
      </tr>
    </thead>
    <tbody>
      ${logsHtml}
    </tbody>
  </table>

  <table class="signature-wrap">
    <tr>
      <td colspan="3" style="text-align: right; font-style: italic; padding-bottom: 8px;">
        ${dateFooter}
      </td>
    </tr>
    <tr>
      <td>
        <div class="sign-title">ĐẠI DIỆN ĐƠN VỊ BẢO HÀNH</div>
        <div class="sign-hint">(Ký, ghi rõ họ tên)</div>
        <div class="sign-space"></div>
      </td>
      <td>
        <div class="sign-title">CÁN BỘ KỸ THUẬT / THỦ KHO</div>
        <div class="sign-hint">(Ký, ghi rõ họ tên)</div>
        <div class="sign-space"></div>
      </td>
      <td>
        <div class="sign-title">THỦ TRƯỞNG ĐƠN VỊ</div>
        <div class="sign-hint">(Ký tên, đóng dấu)</div>
        <div class="sign-space"></div>
      </td>
    </tr>
  </table>
</body>
</html>`;
}

/**
 * Thực hiện in phiếu bảo hành qua một thẻ iframe ẩn (100% Client-Side).
 */
export function printWarrantyDocument(params: WarrantyPrintParams): void {
  const printContent = buildWarrantyPrintHtml(params);
  const blob = new Blob([printContent], { type: 'text/html;charset=utf-8' });
  const blobUrl = URL.createObjectURL(blob);

  const iframe = document.createElement('iframe');
  iframe.setAttribute('aria-hidden', 'true');
  iframe.style.position = 'fixed';
  iframe.style.right = '0';
  iframe.style.bottom = '0';
  iframe.style.width = '0';
  iframe.style.height = '0';
  iframe.style.border = '0';
  iframe.style.visibility = 'hidden';
  iframe.src = blobUrl;

  const cleanup = () => {
    URL.revokeObjectURL(blobUrl);
    iframe.remove();
  };

  const firePrint = () => {
    try {
      iframe.contentWindow?.focus();
      iframe.contentWindow?.print();
    } catch (err) {
      console.error('Print failed', err);
    } finally {
      setTimeout(cleanup, 1000);
    }
  };

  iframe.addEventListener('load', () => {
    setTimeout(firePrint, 250);
  });

  iframe.addEventListener('error', () => {
    cleanup();
    window.print();
  });

  document.body.appendChild(iframe);
}
