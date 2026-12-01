import type { DocFieldKeyDto } from '../../doc-field-key/dto/doc-field-key.dto';
import type { DocType } from '../../doc-type/dto/doc-type.dto';
import type { EndpointConfig } from '../../endpoint-config/dto/endpoint-config.dto';
import { adoptLegacyGridSections, DocTypeConfigDraftStore } from './doc-type-config-draft.store';

/**
 * Đổi thứ tự = đổi VỊ TRÍ trong mảng (backend đánh lại SORT_ORDER theo vị trí khi lưu). Nút ↑ ↓ và kéo-thả
 * phải cùng đi qua `reorder` nên cho cùng một kết quả và không đụng tới dữ liệu khác của bản ghi.
 */
describe('DocTypeConfigDraftStore — đổi thứ tự', () => {
  const editData = (): DocType => ({
    docTypeId: 7,
    code: 'PNK',
    name: 'Phiếu nhập kho',
    status: 1,
    sections: ['A', 'B', 'C', 'D'].map((c, i) => ({
      docTypeSectionId: 100 + i,
      sectionCode: c,
      name: `Khối ${c}`,
      kind: 'FIELDS',
      sortOrder: i + 1,
    })),
    fields: ['F1', 'F2', 'F3', 'F4'].map((k, i) => ({
      docTypeFieldId: 200 + i,
      fieldKey: k,
      widget: 'INPUT',
      sortOrder: i + 1,
      params: [],
    })),
    listCols: ['L1', 'L2', 'L3'].map((k, i) => ({ docTypeListColId: 300 + i, fieldKey: k, sortOrder: i + 1 })),
  });

  const create = (): DocTypeConfigDraftStore => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', editData(), [], []);
    return store;
  };
  const codes = (store: DocTypeConfigDraftStore) => (store.getDraft().sections ?? []).map((s) => s.sectionCode);
  const keys = (store: DocTypeConfigDraftStore) => (store.getDraft().fields ?? []).map((f) => f.fieldKey);
  const cols = (store: DocTypeConfigDraftStore) => (store.getDraft().listCols ?? []).map((c) => c.fieldKey);

  it('↑ ↓ (moveX) và reorder cho CÙNG kết quả', () => {
    const viaButtons = create();
    const viaDrag = create();

    viaButtons.moveField(2, -1);
    viaDrag.reorder('fields', 2, 1);
    expect(keys(viaButtons)).toEqual(['F1', 'F3', 'F2', 'F4']);
    expect(keys(viaDrag)).toEqual(keys(viaButtons));

    viaButtons.moveSection(1, 1);
    viaDrag.reorder('sections', 1, 2);
    expect(codes(viaButtons)).toEqual(['A', 'C', 'B', 'D']);
    expect(codes(viaDrag)).toEqual(codes(viaButtons));

    viaButtons.moveListCol(2, -1);
    viaDrag.reorder('listCols', 2, 1);
    expect(cols(viaButtons)).toEqual(['L1', 'L3', 'L2']);
    expect(cols(viaDrag)).toEqual(cols(viaButtons));
  });

  it('kéo-thả đi nhiều vị trí, xen kẽ với ↑ ↓ vẫn nhất quán', () => {
    const store = create();
    store.reorder('fields', 0, 3);
    expect(keys(store)).toEqual(['F2', 'F3', 'F4', 'F1']);
    store.moveField(3, -1);
    expect(keys(store)).toEqual(['F2', 'F3', 'F1', 'F4']);
    store.reorder('fields', 3, 0);
    expect(keys(store)).toEqual(['F4', 'F2', 'F3', 'F1']);
    store.moveField(0, 1);
    expect(keys(store)).toEqual(['F2', 'F4', 'F3', 'F1']);
  });

  it('giữ nguyên ID/field của bản ghi — chỉ dời vị trí, không clone', () => {
    const store = create();
    const before = store.getDraft().fields ?? [];
    const f1 = before[0];
    store.reorder('fields', 0, 2);
    const after = store.getDraft().fields ?? [];
    expect(after[2]).toBe(f1);
    expect(after.map((f) => f.docTypeFieldId)).toEqual([201, 202, 200, 203]);
    expect(after.map((f) => f.sortOrder)).toEqual([2, 3, 1, 4]); // không tự sửa sortOrder: BE đánh lại theo vị trí
  });

  it('chỉ đổi danh sách được yêu cầu; các danh sách và header khác giữ nguyên tham chiếu', () => {
    const store = create();
    const d0 = store.getDraft();
    store.reorder('sections', 0, 1);
    const d1 = store.getDraft();
    expect(d1.fields).toBe(d0.fields);
    expect(d1.listCols).toBe(d0.listCols);
    expect(d1.sections).not.toBe(d0.sections);
    expect(d1.code).toBe('PNK');
    expect(d1.docTypeId).toBe(7);
  });

  it('no-op (biên / trùng vị trí) không tạo state mới', () => {
    const store = create();
    const d0 = store.getDraft();
    store.moveField(0, -1); // ↑ ở hàng đầu
    store.moveField(3, 1); // ↓ ở hàng cuối
    store.reorder('fields', 1, 1);
    store.reorder('fields', -1, 2);
    store.reorder('fields', 1, 9);
    expect(store.getDraft()).toBe(d0);
  });

  it('danh sách chưa có (undefined) không gây lỗi', () => {
    const store = new DocTypeConfigDraftStore();
    store.init('add', undefined, [], []);
    expect(() => store.reorder('fields', 0, 1)).not.toThrow();
    expect(store.getDraft().fields).toEqual([]);
  });
});

/**
 * Các tab tham chiếu lẫn nhau bằng KHOÁ/MÃ chứ không bằng id (DB không có FOREIGN KEY). Đổi mã hay bỏ một
 * phần tử mà tab khác còn trỏ vào nó là lưu lỗi ở backend — store phải kéo các tham chiếu đi theo.
 */
describe('DocTypeConfigDraftStore — tham chiếu giữa các tab', () => {
  const doc = (): DocType => ({
    docTypeId: 7,
    code: 'PNK',
    name: 'Phiếu nhập kho',
    status: 1,
    sections: [
      { sectionCode: 'BASIS', name: 'Căn cứ', kind: 'FIELDS' },
      { sectionCode: 'GENERAL', name: 'Chung', kind: 'FIELDS' },
      { sectionCode: 'GOODS', name: 'Hàng', kind: 'GRID', gridKey: 'GOODS' },
    ],
    grids: [
      {
        gridKey: 'GOODS',
        name: 'Hàng',
        sourceKind: 'API',
        cols: ['GOODS_ID', 'QTY'],
        params: [{ paramName: 'contractNo', fromFieldKey: 'CONTRACT_NO' }],
      },
    ],
    fields: [
      { fieldKey: 'CONTRACT_NO', widget: 'INPUT', sectionCode: 'BASIS', params: [] },
      { fieldKey: 'POINT_ID', widget: 'SELECT', sectionCode: 'BASIS', params: [] },
      {
        fieldKey: 'SHELF_ID',
        widget: 'SELECT',
        sectionCode: 'BASIS',
        dependsOn: 'POINT_ID',
        params: [{ paramName: 'parentId', fromFieldKey: 'POINT_ID' }],
      },
    ],
    rules: [
      { fieldKey: 'CONTRACT_NO', ruleKind: 'REQUIRED' },
      { fieldKey: 'QTY', gridKey: 'GOODS', ruleKind: 'COMPARE', compareField: 'CONTRACT_NO', compareOp: 'GTE' },
      { fieldKey: 'GOODS_ID', gridKey: 'GOODS', ruleKind: 'REQUIRED' },
    ],
    lookups: [
      {
        triggerField: 'CONTRACT_NO',
        endpointCode: 'EP',
        map: [
          { jsonPath: '$.a', fieldKey: 'POINT_ID' },
          { jsonPath: '$.b', fieldKey: 'SHELF_ID' },
        ],
      },
    ],
    listCols: [{ fieldKey: 'DOC_NO' }, { fieldKey: 'CONTRACT_NO' }],
    templateFields: [{ placeholder: '${GOODS_ID}', sourceKind: 'ATTR', fieldKey: 'GOODS_ID', gridKey: 'GOODS' }],
  });

  const dictionary = (...keys: string[]): DocFieldKeyDto[] =>
    keys.map((fieldKey) => ({ fieldKey, labelVi: fieldKey, dataType: 'STRING' }) as DocFieldKeyDto);

  const create = (fieldKeys: DocFieldKeyDto[] = []): DocTypeConfigDraftStore => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', doc(), fieldKeys, []);
    return store;
  };
  const indexOfField = (store: DocTypeConfigDraftStore, key: string): number =>
    (store.getDraft().fields ?? []).findIndex((f) => f.fieldKey === key);

  describe('khối', () => {
    it('đổi mã khối: trường đang gán khối đi theo mã mới', () => {
      const store = create();
      store.renameSection(0, 'BASIS_V2');
      expect((store.getDraft().fields ?? []).map((f) => f.sectionCode)).toEqual(['BASIS_V2', 'BASIS_V2', 'BASIS_V2']);
      expect(store.getDraft().sections?.[0].sectionCode).toBe('BASIS_V2');
    });

    it('đổi mã khối chứa lưới: lưới đi theo mã mới, trường khối khác không đổi', () => {
      const store = create();
      store.renameSection(2, 'GOODS_BLOCK');
      expect(store.getDraft().grids?.[0].sectionCode).toBe('GOODS_BLOCK');
      expect((store.getDraft().fields ?? []).map((f) => f.sectionCode)).toEqual(['BASIS', 'BASIS', 'BASIS']);
    });

    it('isSectionCodeTaken: không phân biệt hoa/thường và bỏ qua chính dòng đang sửa', () => {
      const store = create();
      expect(store.isSectionCodeTaken('general')).toBe(true);
      expect(store.isSectionCodeTaken('general', 1)).toBe(false);
      expect(store.isSectionCodeTaken('NEW')).toBe(false);
    });

    it('nạp cấu hình cũ: khối GRID thành khối thường, lưới nhận mã khối đó (29/10)', () => {
      const store = create();
      expect(store.getDraft().sections?.[2]).toEqual(jasmine.objectContaining({ kind: 'FIELDS', gridKey: null }));
      expect(store.getDraft().grids?.[0].sectionCode).toBe('GOODS');
      expect(store.getDraft().grids?.[0].sortOrder).toBeUndefined();
      expect(store.sectionContent('GOODS')).toEqual({ fields: 0, grids: 1 });
    });

    it('xoá khối: trường dồn sang khối đầu tiên còn lại, lưới thôi thuộc khối và mất vị trí cũ', () => {
      const store = create();
      store.updateGrid(0, { sectionCode: 'BASIS', sortOrder: 0 });
      store.removeSection(0);
      expect((store.getDraft().fields ?? []).map((f) => f.sectionCode)).toEqual(['GENERAL', 'GENERAL', 'GENERAL']);
      expect(store.getDraft().grids?.[0]).toEqual(jasmine.objectContaining({ sectionCode: null, sortOrder: null }));
    });

    it('nạp cấu hình: mã khối của lưới lệch hoa/thường về đúng mã khối', () => {
      const d = adoptLegacyGridSections({
        code: 'X',
        name: 'X',
        status: 1,
        sections: [{ sectionCode: 'QUALITY', name: 'Q', kind: 'FIELDS' }, { sectionCode: 'OLD', name: 'O', kind: 'grid' }],
        grids: [{ gridKey: 'CRITERIA', name: 'C', sourceKind: 'MANUAL', cols: [], sectionCode: 'quality' }],
      });
      expect(d.grids?.[0].sectionCode).toBe('QUALITY');
      expect(d.sections?.[1].kind).toBe('FIELDS');
    });

    it('thêm trường: vào khối đã có trường, không vào khối chỉ chứa lưới đứng đầu', () => {
      const store = create(dictionary('NOTE'));
      store.reorder('sections', 2, 0); // khối GOODS (chỉ lưới) lên đầu
      store.addField('NOTE');
      expect(store.getDraft().fields?.at(-1)?.sectionCode).toBe('BASIS');
    });
  });

  describe('bỏ trường', () => {
    it('gỡ luật, luật so sánh, lấy dữ liệu ngoài, cột danh sách và tham số lưới đang trỏ vào trường bị bỏ', () => {
      const store = create();
      const index = indexOfField(store, 'CONTRACT_NO');

      // 2 luật (REQUIRED + COMPARE so với nó) + 1 lấy dữ liệu ngoài (trigger) + 1 cột danh sách + 1 tham số lưới
      expect(store.fieldRemovalImpact(index)).toBe(5);
      store.removeField(index);

      const d = store.getDraft();
      expect((d.fields ?? []).map((f) => f.fieldKey)).toEqual(['POINT_ID', 'SHELF_ID']);
      expect((d.rules ?? []).map((r) => r.fieldKey)).toEqual(['GOODS_ID']);
      expect(d.lookups).toEqual([]);
      expect((d.listCols ?? []).map((c) => c.fieldKey)).toEqual(['DOC_NO']);
      expect(d.grids?.[0].params).toEqual([]);
    });

    it('bỏ trường cha: phụ thuộc, tham số và ánh xạ trỏ vào nó bị gỡ, phần còn lại giữ nguyên', () => {
      const store = create();
      const index = indexOfField(store, 'POINT_ID');

      expect(store.fieldRemovalImpact(index)).toBe(3); // dependsOn + 1 tham số + 1 ánh xạ
      store.removeField(index);

      const shelf = (store.getDraft().fields ?? []).find((f) => f.fieldKey === 'SHELF_ID');
      expect(shelf?.dependsOn).toBeNull();
      expect(shelf?.params).toEqual([]);
      expect(store.getDraft().lookups?.[0].map?.map((m) => m.fieldKey)).toEqual(['SHELF_ID']);
      expect(store.getDraft().rules?.length).toBe(3);
    });

    it('khoá vẫn còn là cột của một lưới thì tham chiếu tới nó được giữ', () => {
      const store = create();
      store.addField('GOODS_ID'); // GOODS_ID vừa là trường đầu form vừa là cột lưới GOODS
      const index = indexOfField(store, 'GOODS_ID');

      expect(store.fieldRemovalImpact(index)).toBe(0);
      store.removeField(index);

      expect(store.getDraft().rules?.some((r) => r.fieldKey === 'GOODS_ID')).toBe(true);
    });
  });

  describe('lưới', () => {
    it('bỏ cột lưới: luật so sánh của cột đó bị gỡ', () => {
      const store = create();
      store.removeGridCol(0, 1); // QTY
      expect((store.getDraft().rules ?? []).map((r) => r.fieldKey)).toEqual(['CONTRACT_NO', 'GOODS_ID']);
    });

    it('đổi mã lưới: dòng ánh xạ mẫu in đi theo mã mới, lưới vẫn ở khối cũ', () => {
      const store = create();
      store.updateGrid(0, { gridKey: 'HANG' });
      expect(store.getDraft().grids?.[0].sectionCode).toBe('GOODS');
      expect(store.getDraft().templateFields?.[0].gridKey).toBe('HANG');
    });

    it('xoá lưới ở khối còn trường: khối giữ nguyên', () => {
      const store = create();
      store.updateGrid(0, { sectionCode: 'BASIS' });
      store.removeGrid(0);
      expect(store.getDraft().sections?.map((s) => s.sectionCode)).toEqual(['BASIS', 'GENERAL', 'GOODS']);
    });

    it('đổi thứ tự lưới: thứ tự ở tab Lưới là thứ tự lưu', () => {
      const store = create();
      store.addGrid();
      store.reorder('grids', 1, 0);
      expect(store.getDraft().grids?.map((g) => g.gridKey)).toEqual(['GRID2', 'GOODS']);
    });

    it('gỡ cột đang dùng để tách bảng: thôi tách', () => {
      const store = create();
      store.updateGrid(0, { groupByField: 'QTY' });
      store.removeGridCol(0, 1); // QTY
      expect(store.getDraft().grids?.[0].groupByField).toBeNull();
    });

    it('xoá lưới: mẫu in về "Không lặp", khối lưới mất, và luật dùng cột của lưới bị gỡ', () => {
      const store = create();
      expect(store.gridRemovalImpact(0)).toBe(2); // luật của QTY và của GOODS_ID
      store.removeGrid(0);

      const d = store.getDraft();
      expect(d.grids).toEqual([]);
      expect(d.sections?.map((s) => s.sectionCode)).toEqual(['BASIS', 'GENERAL']);
      expect(d.templateFields?.[0].gridKey).toBeNull();
      expect((d.rules ?? []).map((r) => r.fieldKey)).toEqual(['CONTRACT_NO']);
    });

    it('thêm lưới từ mẫu: giữ cột có trong Từ điển, bỏ tham số trỏ vào cột không có', () => {
      const store = create(dictionary('SERIAL_NO', 'GOODS_ID', 'UOM'));
      store.addGrid({
        code: 'SERIAL',
        name: 'Danh sách serial',
        sourceKind: 'STOCK',
        hasTotalRow: 0,
        allowImportXls: 1,
        cols: ['SERIAL_NO', 'GOODS_ID', 'WAREHOUSE_ID', 'UOM'],
        params: [
          { paramName: 'warehouseId', fromFieldKey: 'WAREHOUSE_ID' },
          { paramName: 'status', fixedValue: 'IN_STOCK' },
        ],
      });

      const grid = store.getDraft().grids?.[1];
      expect(grid).toEqual(
        jasmine.objectContaining({ gridKey: 'SERIAL', name: 'Danh sách serial', sourceKind: 'STOCK', allowImportXls: 1 }),
      );
      expect(grid?.cols).toEqual(['SERIAL_NO', 'GOODS_ID', 'UOM']);
      expect(grid?.params?.map((p) => p.paramName)).toEqual(['status']);
      // tự tạo kèm khối riêng cho lưới, lưới gắn vào khối đó
      expect(store.getDraft().sections?.some((s) => s.sectionCode === 'SERIAL' && s.kind === 'FIELDS')).toBe(true);
      expect(grid?.sectionCode).toBe('SERIAL');
    });

    it('thêm lưới trống: mã GRID{n} chưa dùng', () => {
      const store = create();
      store.addGrid();
      expect(store.getDraft().grids?.[1].gridKey).toBe('GRID2');
    });
  });

  it('thêm cấu hình lấy dữ liệu ngoài: điểm kết nối để TRỐNG dù đã có điểm để chọn', () => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', doc(), [], [{ code: 'EP', name: 'Điểm' } as EndpointConfig]);
    store.addLookup();
    expect(store.getDraft().lookups?.[1].endpointCode).toBe('');
  });

  it('isDirty: false khi vừa mở, true khi sửa BẤT KỲ tab nào', () => {
    const store = create();
    expect(store.isDirty()).toBe(false);
    store.addRule();
    expect(store.isDirty()).toBe(true);
  });
});

/**
 * Khoá hệ thống (DOC_FIELD_KEY.IS_LOCKED = 1) — cau-hinh-chung-tu.md §4.6: giá trị lưu ở một cột NVARCHAR2 nên DB
 * không còn NOT NULL; luật Bắt buộc nhập của khoá hệ thống được thêm sẵn và khoá lại. Quét placeholder thật: store
 * chỉ nhận danh sách đọc từ tệp mẫu rồi đoán nguồn theo tên.
 */
describe('DocTypeConfigDraftStore — khoá hệ thống và quét placeholder', () => {
  const key = (fieldKey: string, extra: Partial<DocFieldKeyDto> = {}): DocFieldKeyDto =>
    ({ fieldKey, labelVi: fieldKey, dataType: 'STRING', isLocked: 0, ...extra }) as DocFieldKeyDto;

  const dictionary = [
    key('GOODS_ID', { isLocked: 1 }),
    key('WAREHOUSE_ID', { isLocked: 1 }),
    key('CONTRACT_NO'),
    key('DOC_NO', { storage: 'HEADER' }),
  ];

  const create = (doc: Partial<DocType> = {}): DocTypeConfigDraftStore => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', { docTypeId: 7, code: 'PNK', name: 'Phiếu nhập kho', status: 1, ...doc }, dictionary, []);
    return store;
  };
  const requiredRuleKeys = (store: DocTypeConfigDraftStore): string[] =>
    (store.getDraft().rules ?? []).filter((r) => r.ruleKind === 'REQUIRED').map((r) => r.fieldKey);

  describe('luật Bắt buộc nhập của khoá hệ thống', () => {
    it('thêm trường là khoá hệ thống: tự có luật REQUIRED, khoá thường thì không', () => {
      const store = create();
      store.addField('GOODS_ID');
      store.addField('CONTRACT_NO');

      expect(requiredRuleKeys(store)).toEqual(['GOODS_ID']);
    });

    it('thêm cột lưới là khoá hệ thống: cũng tự có luật REQUIRED', () => {
      const store = create({ grids: [{ gridKey: 'GOODS', name: 'Hàng', sourceKind: 'MANUAL', cols: [] }] });
      store.addGridCol(0, 'WAREHOUSE_ID');

      expect(requiredRuleKeys(store)).toEqual(['WAREHOUSE_ID']);
    });

    it('luật của khoá hệ thống bị khoá: không bỏ tick, không xoá', () => {
      const store = create();
      store.addField('GOODS_ID');
      const rule = (store.getDraft().rules ?? [])[0];

      expect(store.isLockedRule(rule)).toBe(true);
      store.setFieldRequired('GOODS_ID', false);
      store.removeRule(0);

      expect(requiredRuleKeys(store)).toEqual(['GOODS_ID']);
    });

    it('khoá thường: bỏ tick và xoá luật vẫn được', () => {
      const store = create();
      store.addField('CONTRACT_NO');
      store.setFieldRequired('CONTRACT_NO', true);
      expect(store.isLockedRule((store.getDraft().rules ?? [])[0])).toBe(false);

      store.setFieldRequired('CONTRACT_NO', false);

      expect(requiredRuleKeys(store)).toEqual([]);
    });

    it('chứng từ cũ thiếu luật: báo khoá còn thiếu và bổ sung được một lần', () => {
      const store = create({
        fields: [
          { fieldKey: 'GOODS_ID', widget: 'INPUT', params: [] },
          { fieldKey: 'CONTRACT_NO', widget: 'INPUT', params: [] },
        ],
      });
      expect(store.systemKeysMissingRequiredRule()).toEqual(['GOODS_ID']);

      store.ensureSystemKeyRules();

      expect(requiredRuleKeys(store)).toEqual(['GOODS_ID']);
      expect(store.systemKeysMissingRequiredRule()).toEqual([]);
    });

    it('bỏ trường hệ thống khỏi chứng từ thì luật khoá của nó đi theo', () => {
      const store = create();
      store.addField('GOODS_ID');

      store.removeField(0);

      expect(requiredRuleKeys(store)).toEqual([]);
    });
  });

  describe('quét placeholder: đoán nguồn theo tên', () => {
    const scanDoc = (): Partial<DocType> => ({
      fields: [{ fieldKey: 'CONTRACT_NO', widget: 'INPUT', params: [] }],
      grids: [{ gridKey: 'GOODS', name: 'Hàng', sourceKind: 'MANUAL', cols: ['GOODS_ID'] }],
    });

    it('mỗi placeholder chưa có dòng được thêm một dòng, đoán nguồn/khoá/vùng lặp', () => {
      const store = create(scanDoc());

      const added = store.addScannedPlaceholders([
        '${DOC_NO}',
        '${SIGNER_NAME}',
        '${CONTRACT_NO}',
        '${GOODS_ID}',
        '${TU_DO}',
      ]);

      expect(added).toBe(5);
      const rows = store.getDraft().templateFields ?? [];
      expect(rows.map((r) => [r.placeholder, r.sourceKind, r.fieldKey ?? null, r.gridKey ?? null])).toEqual([
        ['${DOC_NO}', 'HEADER', 'DOC_NO', null],
        ['${SIGNER_NAME}', 'SIGNATURE', 'SIGNER_NAME', null],
        ['${CONTRACT_NO}', 'ATTR', 'CONTRACT_NO', null],
        ['${GOODS_ID}', 'ATTR', 'GOODS_ID', 'GOODS'],
        ['${TU_DO}', 'ATTR', null, null],
      ]);
    });

    it('placeholder đã có dòng thì bỏ qua; quét lại không thêm gì', () => {
      const store = create(scanDoc());
      store.addScannedPlaceholders(['${CONTRACT_NO}']);

      expect(store.addScannedPlaceholders(['${CONTRACT_NO}'])).toBe(0);
      expect(store.getDraft().templateFields?.length).toBe(1);
    });
  });
});
