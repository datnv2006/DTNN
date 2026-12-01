import { scalarText } from '@utils/scalar-text';
import type { DocType, DocTypeGrid } from '../../category/doc-type/dto/doc-type.dto';
import type { DocHeaderDto } from '../../document-dynamic/dto/document-dynamic.dto';
import { formatDate } from '@utils/format-date';

const htmlText = (value: unknown): string =>
  scalarText(value).replace(
    /[&<>"']/g,
    (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char] ?? char,
  );

function renderGrid(grid: DocTypeGrid, header: DocHeaderDto, labels: Record<string, string>): string {
  const rows = header.gridAttrs?.[grid.gridKey] ?? [];
  const cols = grid.cols.filter((key) => labels[key]);
  if (!(rows.length && cols.length)) {
    return '';
  }
  const headings = cols.map((key) => '<th>' + htmlText(labels[key]) + '</th>').join('');
  const body = rows.map((row, index) => {
    const cells = cols.map((key) => '<td>' + htmlText(row[key]) + '</td>').join('');
    return `<tr><td>${index + 1}</td>${cells}</tr>`;
  }).join('');
  return `<h2>${htmlText(grid.name)}</h2><table><thead><tr><th>STT</th>${headings}</tr></thead>
      <tbody>${body}</tbody></table>`;
}

/** Read-only fallback for document types without a print template; every value comes from the saved record. */
export function stockMovementPreview(header: DocHeaderDto, config: DocType): Blob {
  const values: Record<string, unknown> = {
    DOC_NO: header.docNo,
    DOC_DATE: header.attrs?.['DOC_DATE'] ?? header.createdAt,
    DECISION_NO: header.decisionNo,
    ORDER_NO: header.orderNo,
    VOUCHER_NO: header.voucherNo,
    PLAN_NO: header.planNo,
    PLAN_YEAR: header.planYear,
    CONTRACT_NO: header.contractNo,
    ABSTRACT: header.abstractText,
    NOTE: header.note,
    CONCLUSION: header.conclusion,
    START_DATE: header.startDate,
    END_DATE: header.endDate,
    DEADLINE_DATE: header.deadlineDate,
    ...header.attrs,
  };
  const labels: Record<string, string> = {
    GOODS_CODE: 'Mã hàng',
    GOODS_NAME: 'Tên hàng',
    UOM: 'ĐVT',
    QTY: 'Số lượng',
    TOTAL_QTY: 'Số lượng',
    QUANTITY: 'Số lượng',
    SERIAL_NO: 'Số serial',
    WAREHOUSE_NAME: 'Vị trí lưu kho',
    NOTE: 'Ghi chú',
  };
  for (const field of [...(config.fields ?? []), ...(config.listCols ?? [])]) {
    if (field.label && field.status !== 0) {
      labels[field.fieldKey] = field.label;
    }
  }
  const seen = new Set(['DOC_NO', 'DOC_DATE']);
  const lines: string[] = [];
  const line = (label: string, value: unknown): void => {
    if (value !== null && value !== undefined && value !== '') {
      lines.push(`<div class="field"><strong>${htmlText(label)}:</strong> ${htmlText(value)}</div>`);
    }
  };
  const fields = [...(config.fields ?? [])].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  for (const field of fields) {
    if (seen.has(field.fieldKey) || field.status === 0 || field.widget?.toUpperCase() === 'HIDDEN' || !field.label) {
      continue;
    }
    seen.add(field.fieldKey);
    const value = values[field.fieldKey];
    line(field.label, field.dataType?.toUpperCase() === 'DATE' && value ? formatDate(scalarText(value), false) : value);
  }
  for (const [key, label] of Object.entries({
    DECISION_NO: 'Số quyết định',
    ORDER_NO: 'Số lệnh',
    VOUCHER_NO: 'Số phiếu',
    CONTRACT_NO: 'Số hợp đồng',
    ABSTRACT: 'Trích yếu',
    NOTE: 'Nội dung / ghi chú',
    CONCLUSION: 'Kết luận',
  })) {
    if (!seen.has(key)) {
      line(label, values[key]);
    }
  }
  const tables = (config.grids ?? [])
    .filter((grid) => grid.status !== 0)
    .map((grid) => renderGrid(grid, header, labels))
    .join('');
  const date = formatDate(scalarText(values['DOC_DATE']), false);
  const dateText = date ? ' · Ngày: ' + htmlText(date) : '';
  const html = `<!doctype html><html lang="vi"><head><meta charset="utf-8">
    <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
    <title>${htmlText(header.docNo)}</title><style>
    body{margin:0;background:#e5e7eb;color:#111;font:16px 'Times New Roman',serif}
    article{box-sizing:border-box;max-width:210mm;min-height:260mm;margin:20px auto;background:white;padding:20mm}
    .national{text-align:center;line-height:1.6}h1{text-align:center;font-size:21px;margin:32px 0 12px}
    .meta{text-align:center;margin-bottom:24px}.field{margin:10px 0;white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.6}
    h2{font-size:18px;margin-top:24px}table{border-collapse:collapse;width:100%;font-size:14px}th,td{border:1px solid #aaa;padding:6px}
    .notice{margin-top:30px;font:13px Arial,sans-serif;color:#555}
    @media print{body{background:white}article{margin:0;max-width:none;min-height:0;padding:10mm}.notice{display:none}}
    </style></head><body><article><div class="national"><strong>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</strong><br><strong>Độc lập - Tự do - Hạnh phúc</strong></div>
    <h1>${htmlText(header.docTypeName || config.name)}</h1><div class="meta">Số: ${htmlText(header.docNo)}${dateText}</div>
    ${lines.join('')}${tables}<div class="field"><strong>Người lập:</strong> ${htmlText(header.createdBy || '—')}</div>
    <p class="notice">Nội dung tra cứu từ chứng từ đã lưu. Loại chứng từ này chưa có mẫu in riêng.</p></article></body></html>`;
  return new Blob([html], { type: 'text/html;charset=utf-8' });
}
