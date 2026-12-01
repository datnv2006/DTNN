import {
  autoPassOf,
  type LogItemRow,
  buildLogItemRows,
  checkPeriodText,
  formatLogDateTime,
  groupOfCriteria,
  incidentQtyLabelKey,
  incidentScopeKey,
  incidentStatusKey,
  incidentTargetSummary,
  isValidIncidentQty,
  itemProblemReason,
  itemProblems,
  logContentBadges,
  logPassed,
  logVerdict,
  parseLocalNumber,
  parseThreshold,
} from './preservation-log.util';

describe('preservation-log.util', () => {
  describe('Kỳ kiểm tra tự sinh theo Loại kiểm tra + Ngày kiểm tra', () => {
    const date = new Date(2026, 8, 23, 9, 30); // 23/09/2026

    it('Hàng tuần / tháng / quý / năm ra đúng mẫu của đặc tả', () => {
      expect(checkPeriodText('TUAN', date)).toBe('Tuần 39/2026');
      expect(checkPeriodText('THANG', date)).toBe('Tháng 09/2026');
      expect(checkPeriodText('QUY', date)).toBe('Quý III/2026');
      expect(checkPeriodText('NAM', date)).toBe('Năm 2026');
    });

    it('Hàng ngày và Đột xuất KHÔNG có kỳ', () => {
      expect(checkPeriodText('NGAY', date)).toBe('');
      expect(checkPeriodText('DOT_XUAT', date)).toBe('');
    });

    it('chưa chọn loại hoặc chưa có ngày thì để trống', () => {
      expect(checkPeriodText(null, date)).toBe('');
      expect(checkPeriodText('TUAN', null)).toBe('');
    });
  });

  it('Ngày kiểm tra hiển thị dd/MM/yyyy HH:mm, không kèm giây', () => {
    expect(formatLogDateTime('2026-09-30T08:05:00')).toBe('30/09/2026 08:05');
    expect(formatLogDateTime('2026-09-18')).toBe('18/09/2026 00:00');
    expect(formatLogDateTime(null)).toBe('');
  });

  describe('đọc số và ngưỡng', () => {
    it('đọc số kiểu Việt lẫn kiểu máy, từ chối chuỗi không phải số', () => {
      expect(parseLocalNumber('13,5')).toBe(13.5);
      expect(parseLocalNumber(' 13.5 ')).toBe(13.5);
      expect(parseLocalNumber('-2')).toBe(-2);
      expect(parseLocalNumber('13,5%')).toBeNull();
      expect(parseLocalNumber('')).toBeNull();
    });

    it('đọc ngưỡng so sánh và ngưỡng khoảng trong Mô tả', () => {
      expect(parseThreshold('≤ 13,5')).toEqual({ op: '<=', value: 13.5 });
      expect(parseThreshold('Độ ẩm >= 5 %')).toEqual({ op: '>=', value: 5 });
      expect(parseThreshold('Từ 10 - 15')).toEqual({ op: 'range', value: 10, max: 15 });
      expect(parseThreshold('Không mối mọt')).toBeNull();
    });

    it('số trơn (không dấu so sánh): "tối thiểu"/"không dưới" → ≥, còn lại → ≤ (đặc tả dòng 168, tester 21/10)', () => {
      expect(parseThreshold('Nhiệt độ khối hạt 25 °C')).toEqual({ op: '<=', value: 25 });
      expect(parseThreshold('Tối đa 13,5 %')).toEqual({ op: '<=', value: 13.5 });
      expect(parseThreshold('Tối thiểu 5 %')).toEqual({ op: '>=', value: 5 });
      expect(parseThreshold('Không dưới 70')).toEqual({ op: '>=', value: 70 });
      expect(autoPassOf('Nhiệt độ khối hạt 25 °C', '24,5')).toBe(1);
      expect(autoPassOf('Nhiệt độ khối hạt 25 °C', '26')).toBe(0);
      // Câu mô tả không có số (vd dòng mẫu của file import) → vẫn chấm tay.
      expect(parseThreshold('Mô tả mẫu cho chỉ tiêu tình trạng bao bì')).toBeNull();
    });

    it('tester 26/10: số dính trong mã ("ST1", "WS3", "CT_BQ_T03") KHÔNG phải ngưỡng — chấm tay, đo 100 không thành Không đạt', () => {
      expect(parseThreshold('Mô tả ST1')).toBeNull();
      expect(parseThreshold('Dòng hợp lệ WS3')).toBeNull();
      expect(parseThreshold('Theo CT_BQ_T03')).toBeNull();
      expect(autoPassOf('Mô tả ST1', '100')).toBeNull();
      // Mã đứng trước một ngưỡng thật thì vẫn đọc ngưỡng thật; đơn vị dính sau số vẫn đọc được.
      expect(parseThreshold('ST1: tối đa 14%')).toEqual({ op: '<=', value: 14 });
      expect(parseThreshold('Nhiệt độ 32°C')).toEqual({ op: '<=', value: 32 });
      expect(parseThreshold('Lô A1 từ 10 - 15')).toEqual({ op: 'range', value: 10, max: 15 });
    });
  });

  describe('tự tính Đạt / Không đạt nhóm Kỹ thuật', () => {
    it('so giá trị đo với ngưỡng', () => {
      expect(autoPassOf('≤ 13,5', '13,2')).toBe(1);
      expect(autoPassOf('≤ 13,5', '14')).toBe(0);
      expect(autoPassOf('10 - 15', '15')).toBe(1);
    });

    it('ƯU TIÊN số nhập tay; chỉ dùng số IoT khi ô nhập tay trống', () => {
      expect(autoPassOf('≤ 13,5', '14', '12')).toBe(0);
      expect(autoPassOf('≤ 13,5', '', '12')).toBe(1);
    });

    it('không có ngưỡng hoặc chưa có số → không tự tính', () => {
      expect(autoPassOf('Không mối mọt', '12')).toBeNull();
      expect(autoPassOf('≤ 13,5', '', '')).toBeNull();
    });
  });

  describe('gom nhóm chỉ tiêu', () => {
    it('theo Loại chỉ tiêu đã khai; dữ liệu cũ chưa khai: kiểu Số → Kỹ thuật, còn lại → Cảm quan', () => {
      expect(groupOfCriteria({ indicatorType: 'HOA_LY', dataType: 'NUMBER' })).toBe('HOA_LY');
      expect(groupOfCriteria({ indicatorType: null, dataType: 'NUMBER' })).toBe('KY_THUAT');
      expect(groupOfCriteria({ indicatorType: null, dataType: 'DROPDOWN' })).toBe('CAM_QUAN');
    });

    it('xếp Cảm quan → Kỹ thuật → Hóa lý, luôn nối 3 chỉ tiêu Điều kiện bảo quản cố định ở cuối', () => {
      const rows = buildLogItemRows([
        { criteriaId: 2, criteriaName: 'Độ ẩm', dataType: 'NUMBER', indicatorType: 'KY_THUAT', requirement: '≤ 13,5' },
        { criteriaId: 3, criteriaName: 'Tạp chất', dataType: 'NUMBER', indicatorType: 'HOA_LY', requirement: 'Theo QCVN' },
        { criteriaId: 1, criteriaName: 'Màu sắc', dataType: 'DROPDOWN', indicatorType: 'CAM_QUAN' },
      ]);

      expect(rows.map((row) => row.indicatorType)).toEqual([
        'CAM_QUAN',
        'KY_THUAT',
        'HOA_LY',
        'DIEU_KIEN_BQ',
        'DIEU_KIEN_BQ',
        'DIEU_KIEN_BQ',
      ]);
      expect(rows.map((row) => row.seqNo)).toEqual([1, 2, 3, 4, 5, 6]);
      // Chỉ Kỹ thuật kiểu Số có ngưỡng đọc được mới tự tính; Hóa lý không ngưỡng thì chọn tay.
      expect(rows[1].autoPass).toBe(true);
      expect(rows[2].autoPass).toBe(false);
      expect(rows[3].criteriaId).toBeNull();
    });

    it('không có chỉ tiêu nào khớp thì nhóm Điều kiện bảo quản cố định vẫn hiện', () => {
      expect(buildLogItemRows([]).map((row) => row.criteriaName)).toEqual([
        'Tình trạng bao bì',
        'Vệ sinh kho',
        'Côn trùng/sinh vật gây hại',
      ]);
    });

    it('mở lại ghi chép đã lưu: giữ kết quả đã nhập theo đúng chỉ tiêu', () => {
      const rows = buildLogItemRows(
        [{ criteriaId: 2, criteriaName: 'Độ ẩm', dataType: 'NUMBER', indicatorType: 'KY_THUAT', requirement: '≤ 13,5' }],
        [
          { criteriaId: 2, measuredValue: '13', isPass: 1 },
          { criteriaId: null, criteriaName: 'Vệ sinh kho', isPass: 0, failReason: 'Bụi' },
        ],
      );

      expect(rows[0].measuredValue).toBe('13');
      expect(rows[0].isPass).toBe(1);
      expect(rows.find((row) => row.criteriaName === 'Vệ sinh kho')?.failReason).toBe('Bụi');
    });
  });

  describe('điều kiện hợp lệ của một chỉ tiêu', () => {
    const rows = buildLogItemRows([
      { criteriaId: 2, criteriaName: 'Độ ẩm', dataType: 'NUMBER', indicatorType: 'KY_THUAT' },
    ]);
    const numberRow = rows[0];
    const fixedRow = rows[1];

    it('phải VỪA có giá trị VỪA tích Đạt/Không đạt', () => {
      expect(itemProblems({ ...numberRow })).toEqual(['value', 'result']);
      expect(itemProblems({ ...numberRow, measuredValue: '13', isPass: 1 })).toEqual([]);
    });

    it('Không đạt thì bắt buộc có lý do', () => {
      expect(itemProblems({ ...numberRow, measuredValue: '15', isPass: 0 })).toEqual(['reason']);
      expect(itemProblems({ ...numberRow, measuredValue: '15', isPass: 0, failReason: 'Ẩm' })).toEqual([]);
    });

    it('nhóm Điều kiện bảo quản cố định không có ô giá trị — chỉ cần tích', () => {
      expect(itemProblems({ ...fixedRow })).toEqual(['result']);
      expect(itemProblems({ ...fixedRow, isPass: 1 })).toEqual([]);
    });
  });

  describe('Kết luận buổi kiểm tra + cột nhật ký (đặc tả 21/10)', () => {
    it('Thanh tổng hợp: chưa có / còn chỉ tiêu chưa tích → ĐANG KIỂM TRA; đủ mà tất cả Đạt → ĐẠT; có Không đạt → KHÔNG ĐẠT', () => {
      expect(logVerdict([])).toEqual({ verdict: 'CHECKING', passed: 0, failed: 0 });
      expect(logVerdict([{ isPass: 1 }, { isPass: null }])).toEqual({ verdict: 'CHECKING', passed: 1, failed: 0 });
      expect(logVerdict([{ isPass: 1 }, { isPass: 1 }])).toEqual({ verdict: 'PASS', passed: 2, failed: 0 });
      expect(logVerdict([{ isPass: 1 }, { isPass: 0 }])).toEqual({ verdict: 'FAIL', passed: 1, failed: 1 });
    });

    it('Nội dung kiểm tra: badge số chỉ tiêu theo nhóm, đúng thứ tự, bỏ nhóm không có', () => {
      const badges = logContentBadges([
        { indicatorType: 'DIEU_KIEN_BQ' },
        { indicatorType: 'CAM_QUAN' },
        { indicatorType: 'DIEU_KIEN_BQ' },
        { indicatorType: 'DIEU_KIEN_BQ' },
      ]);
      expect(badges.map((badge) => `${badge.label} (${badge.count})`)).toEqual(['Cảm quan (1)', 'Điều kiện bảo quản (3)']);
    });

    it('Kết quả kiểm tra: Đạt khi không có chỉ tiêu Không đạt; không có chỉ tiêu → null', () => {
      expect(logPassed([{ isPass: 1 }, { isPass: 1 }])).toBeTrue();
      expect(logPassed([{ isPass: 1 }, { isPass: 0 }])).toBeFalse();
      expect(logPassed([])).toBeNull();
    });

    it('Trạng thái / Phạm vi xử lý: dòng không có sự cố hoặc chưa nhập kết quả → null (hiện "—")', () => {
      expect(incidentStatusKey('DANG_XU_LY')).toBe('qualityPreservationBook.incident.statusProcessing');
      expect(incidentStatusKey('DA_XU_LY')).toBe('qualityPreservationBook.incident.statusResolved');
      expect(incidentStatusKey(null)).toBeNull();
      expect(incidentScopeKey('IN_AUTHORITY')).toBe('qualityPreservationBook.incident.scopeIn');
      expect(incidentScopeKey('OUT_AUTHORITY')).toBe('qualityPreservationBook.incident.scopeOut');
      expect(incidentScopeKey(undefined)).toBeNull();
    });
  });
});

describe('itemProblemReason — lý do chỉ tiêu chưa hoàn tất (popup "Chưa thể ký số", So-bao-quan.md nút Ký số ngay)', () => {
  const row = (patch: Partial<LogItemRow>): LogItemRow =>
    ({ key: 'C1', criteriaId: 1, indicatorType: 'KY_THUAT', criteriaName: 'X', dataType: 'NUMBER', autoPass: false, isPass: null,
      measuredValue: null, failReason: null, ...patch }) as LogItemRow;

  it('đủ → null; Không đạt thiếu lý do → reason', () => {
    expect(itemProblemReason(row({ isPass: 1, measuredValue: '30' }))).toBeNull();
    expect(itemProblemReason(row({ isPass: 0, measuredValue: '30' }))).toBe('reason');
  });

  it('chỉ tiêu tự chấm theo ngưỡng thiếu giá trị → valueAuto; nhập tay thiếu cả hai → none; chỉ thiếu giá trị → value', () => {
    expect(itemProblemReason(row({ autoPass: true }))).toBe('valueAuto');
    expect(itemProblemReason(row({}))).toBe('none');
    expect(itemProblemReason(row({ isPass: 1 }))).toBe('value');
  });

  it('có giá trị nhưng chưa tích → result', () => {
    expect(itemProblemReason(row({ measuredValue: '30' }))).toBe('result');
  });
});

describe('Đối tượng có sự cố của Sổ Vật tư - thiết bị (So-bao-quan.md 28/10)', () => {
  /** Dịch giả: trả khóa kèm tham số để thấy câu được ráp từ đâu. */
  const t = (key: string, params?: Record<string, unknown>): string => {
    const text: Record<string, string> = {
      'qualityPreservationBook.incident.targetGoods': 'Hàng hóa',
      'qualityPreservationBook.incident.targetAccessory': 'Phụ kiện',
      'qualityPreservationBook.incident.summaryAccessory': `Phụ kiện: ${params?.['name']}`,
      'qualityPreservationBook.incident.summaryQty': `— SL: ${params?.['qty']}`,
    };
    return text[key] ?? key;
  };

  describe('incidentTargetSummary — dòng chữ nhỏ dưới ô tick + tooltip', () => {
    it('Phụ kiện: "Phụ kiện: <Tên (Mã)> — SL: 2"', () => {
      expect(
        incidentTargetSummary(
          { incidentTarget: 'ACCESSORY', incidentAccessoryName: 'Túi đựng nhà bạt (PK-NB-01)', incidentQty: 2 },
          t,
        ),
      ).toBe('Phụ kiện: Túi đựng nhà bạt (PK-NB-01) — SL: 2');
    });

    it('Hàng hóa: "Hàng hóa — SL: 5"', () => {
      expect(incidentTargetSummary({ incidentTarget: 'GOODS', incidentQty: 5 }, t)).toBe('Hàng hóa — SL: 5');
    });

    it('không có Số lượng thì bỏ phần "— SL" (md: không bắt buộc nhập)', () => {
      expect(incidentTargetSummary({ incidentTarget: 'GOODS', incidentQty: null }, t)).toBe('Hàng hóa');
      expect(
        incidentTargetSummary({ incidentTarget: 'ACCESSORY', incidentAccessoryName: 'Dây (PK-1)' }, t),
      ).toBe('Phụ kiện: Dây (PK-1)');
    });

    it('chưa nhập đối tượng (dòng chưa xử lý, sổ Lương thực / Muối) → null, không hiện gì', () => {
      expect(incidentTargetSummary({}, t)).toBeNull();
      expect(incidentTargetSummary({ incidentTarget: null, incidentQty: 3 }, t)).toBeNull();
    });

    it('Phụ kiện thiếu tên lưu sẵn (dữ liệu dở): hiện nhãn "Phụ kiện" thay vì "Phụ kiện: " trống', () => {
      expect(incidentTargetSummary({ incidentTarget: 'ACCESSORY', incidentAccessoryName: '  ' }, t)).toBe('Phụ kiện');
    });

    it('Số lượng 0 vẫn được hiện (khác "không nhập")', () => {
      expect(incidentTargetSummary({ incidentTarget: 'GOODS', incidentQty: 0 }, t)).toBe('Hàng hóa — SL: 0');
    });
  });

  it('nhãn ô Số lượng đổi theo đối tượng', () => {
    expect(incidentQtyLabelKey('GOODS')).toBe('qualityPreservationBook.incident.qtyGoods');
    expect(incidentQtyLabelKey(null)).toBe('qualityPreservationBook.incident.qtyGoods');
    expect(incidentQtyLabelKey('ACCESSORY')).toBe('qualityPreservationBook.incident.qtyAccessory');
  });

  it('Số lượng hợp lệ khi trống hoặc là số nguyên > 0', () => {
    for (const ok of [null, undefined, '', '  ', 1, '25']) {
      expect(isValidIncidentQty(ok)).withContext(`${ok}`).toBeTrue();
    }
    for (const bad of [0, '0', -2, 1.5, 'abc']) {
      expect(isValidIncidentQty(bad)).withContext(`${bad}`).toBeFalse();
    }
  });
});
