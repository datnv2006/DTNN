import { parseBpmnLite } from './bpmn-xml-lite';
import { validateDiagram } from './diagram-validator';
import {
  parseSignRoleByWarehouse,
  serializeSignRoleByWarehouse,
  validateWarehouseRows,
} from './sign-role-by-warehouse';
import { STEP_PROP, readStepConfig, writeStepConfig } from './step-config';

/** Modeler giả đủ cho writeStepConfig: factory dựng object moddle tối giản, modeling gán thuộc tính. */
function fakeModeler() {
  return {
    get: (name: string) =>
      name === 'bpmnFactory'
        ? { create: (type: string, attrs: object) => ({ $type: type, ...attrs }) }
        : {
            updateModdleProperties: (_el: unknown, target: any, props: Record<string, unknown>) => {
              for (const [k, v] of Object.entries(props)) {
                if (v === undefined) { delete target[k]; } else { target[k] = v; }
              }
            },
          },
  };
}

const newTask = () => ({ businessObject: { $type: 'bpmn:UserTask', id: 'T1', name: 'Ký' } });
const props = (el: any): { name: string; value: string }[] =>
  (el.businessObject.extensionElements?.values.find((v: any) => v.$type === 'flowable:Properties')?.values ?? []).map(
    (p: any) => ({ name: p.name, value: p.value }), // bỏ $parent (vòng tham chiếu) khỏi so sánh
  );

describe('sign-role-by-warehouse: parse / serialize', () => {
  it('đọc mảng JSON; warehouseId chấp nhận chuỗi số, scopeLevel null → rỗng', () => {
    const rows = parseSignRoleByWarehouse('[{"warehouseId":12,"signRole":"DEPUTY","scopeLevel":"BRANCH"},{"warehouseId":"13","signRole":" KEEPER ","scopeLevel":null}]');
    expect(rows).toEqual([
      { warehouseId: 12, signRole: 'DEPUTY', scopeLevel: 'BRANCH' },
      { warehouseId: 13, signRole: 'KEEPER', scopeLevel: '' },
    ]);
  });

  it('JSON hỏng / không phải mảng / rỗng ⇒ bảng rỗng, không ném lỗi', () => {
    for (const bad of ['{oops', '{"a":1}', '"x"', '', '   ', null, undefined]) {
      expect(parseSignRoleByWarehouse(bad)).withContext(String(bad)).toEqual([]);
    }
  });

  it('phần tử không phải object bị bỏ; warehouseId thiếu/rác ⇒ null (để validator bắt)', () => {
    expect(parseSignRoleByWarehouse('[1,null,{"signRole":"A"},{"warehouseId":"abc","signRole":"B"}]')).toEqual([
      { warehouseId: null, signRole: 'A', scopeLevel: '' },
      { warehouseId: null, signRole: 'B', scopeLevel: '' },
    ]);
  });

  it('serialize: rỗng ⇒ chuỗi rỗng; cấp trống ⇒ null', () => {
    expect(serializeSignRoleByWarehouse([])).toBe('');
    expect(serializeSignRoleByWarehouse(null)).toBe('');
    expect(JSON.parse(serializeSignRoleByWarehouse([{ warehouseId: 5, signRole: 'X', scopeLevel: '' }]))).toEqual([
      { warehouseId: 5, signRole: 'X', scopeLevel: null },
    ]);
  });
});

describe('validateWarehouseRows', () => {
  it('hợp lệ ⇒ toàn null', () => {
    expect(validateWarehouseRows([{ warehouseId: 1, signRole: 'A', scopeLevel: '' }, { warehouseId: 2, signRole: 'B', scopeLevel: 'DEPT' }])).toEqual([null, null]);
  });

  it('kho bắt buộc, vai bắt buộc, trùng kho báo ở dòng sau', () => {
    expect(
      validateWarehouseRows([
        { warehouseId: null, signRole: 'A', scopeLevel: '' },
        { warehouseId: 3, signRole: '', scopeLevel: '' },
        { warehouseId: 4, signRole: 'A', scopeLevel: '' },
        { warehouseId: 4, signRole: 'B', scopeLevel: '' },
      ]),
    ).toEqual(['warehouseRequired', 'signRoleRequired', null, 'warehouseDuplicate']);
  });
});

describe('step-config: signRoleByWarehouse đọc/ghi', () => {
  it('round-trip: ghi rồi đọc lại đúng dòng; property tên signRoleByWarehouse', () => {
    const el = newTask();
    const rows = [
      { warehouseId: 12, signRole: 'DEPUTY', scopeLevel: 'BRANCH' },
      { warehouseId: 13, signRole: 'KEEPER', scopeLevel: '' },
    ];
    writeStepConfig(fakeModeler(), el, { ...readStepConfig(el), signRole: 'LEADER', signRoleByWarehouse: rows });

    expect(props(el).map((p) => p.name)).toEqual(['signRole', STEP_PROP.SIGN_ROLE_BY_WAREHOUSE]);
    const back = readStepConfig(el);
    expect(back.signRole).toBe('LEADER');
    expect(back.signRoleByWarehouse).toEqual(rows);
    expect(back.unknown).toEqual({});
  });

  it('bảng rỗng ⇒ gỡ property (không còn khối Properties khi không còn gì)', () => {
    const el = newTask();
    const modeler = fakeModeler();
    writeStepConfig(modeler, el, { ...readStepConfig(el), signRoleByWarehouse: [{ warehouseId: 1, signRole: 'A', scopeLevel: '' }] });
    expect(props(el)).toHaveSize(1);

    writeStepConfig(modeler, el, { ...readStepConfig(el), signRoleByWarehouse: [] });
    expect(props(el)).toEqual([]);
    expect((el.businessObject as any).extensionElements).toBeUndefined();
  });

  it('bảng rỗng nhưng còn property khác ⇒ chỉ gỡ signRoleByWarehouse', () => {
    const el = newTask();
    const modeler = fakeModeler();
    writeStepConfig(modeler, el, { ...readStepConfig(el), signRole: 'A', signRoleByWarehouse: [{ warehouseId: 1, signRole: 'B', scopeLevel: '' }] });
    writeStepConfig(modeler, el, { ...readStepConfig(el), signRoleByWarehouse: [] });
    expect(props(el)).toEqual([{ name: 'signRole', value: 'A' }]);
  });

  it('JSON hỏng trong XML ⇒ bảng rỗng, không đụng tới field khác, không phải property lạ', () => {
    const el: any = newTask();
    el.businessObject.extensionElements = {
      values: [{ $type: 'flowable:Properties', values: [{ name: 'signRole', value: 'A' }, { name: STEP_PROP.SIGN_ROLE_BY_WAREHOUSE, value: '[{bad' }] }],
    };
    const cfg = readStepConfig(el);
    expect(cfg.signRoleByWarehouse).toEqual([]);
    expect(cfg.signRole).toBe('A');
    expect(cfg.unknown).toEqual({});
  });

  it('đọc từ BPMN XML thật (attribute value chứa dấu nháy kép đã escape)', () => {
    const xml = `<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:flowable="http://flowable.org/bpmn">
      <bpmn:process id="P"><bpmn:userTask id="T1" name="Ký"><bpmn:extensionElements><flowable:properties>
        <flowable:property name="signRoleByWarehouse" value="[{&quot;warehouseId&quot;:12,&quot;signRole&quot;:&quot;DEPUTY&quot;,&quot;scopeLevel&quot;:&quot;BRANCH&quot;}]"/>
      </flowable:properties></bpmn:extensionElements></bpmn:userTask></bpmn:process></bpmn:definitions>`;
    const task = parseBpmnLite(xml).rootElements[0].flowElements[0];
    expect(readStepConfig({ businessObject: task }).signRoleByWarehouse).toEqual([{ warehouseId: 12, signRole: 'DEPUTY', scopeLevel: 'BRANCH' }]);
  });
});

describe('validateDiagram: vai ký riêng theo kho', () => {
  const taskWith = (value: string) => ({
    $type: 'bpmn:UserTask',
    id: 'T1',
    name: 'Ký duyệt',
    extensionElements: { values: [{ $type: 'flowable:Properties', values: [{ name: STEP_PROP.SIGN_ROLE_BY_WAREHOUSE, value }] }] },
  });
  const issues = (task: any) =>
    validateDiagram({ rootElements: [{ $type: 'bpmn:Process', id: 'P', flowElements: [task] }] })
      .filter((i) => i.key.includes('warehouseSignRole'));

  it('hợp lệ ⇒ không lỗi', () => {
    expect(issues(taskWith('[{"warehouseId":1,"signRole":"A"},{"warehouseId":2,"signRole":"B"}]'))).toEqual([]);
  });

  it('thiếu kho / thiếu vai / trùng kho — kèm tên bước và số dòng', () => {
    const got = issues(taskWith('[{"signRole":"A"},{"warehouseId":2},{"warehouseId":3,"signRole":"A"},{"warehouseId":3,"signRole":"B"}]'));
    expect(got).toEqual([
      { key: 'workflow.validate.warehouseSignRoleNoWarehouse', params: { name: 'Ký duyệt', row: '1' } },
      { key: 'workflow.validate.warehouseSignRoleNoRole', params: { name: 'Ký duyệt', row: '2' } },
      { key: 'workflow.validate.warehouseSignRoleDuplicate', params: { name: 'Ký duyệt', row: '4' } },
    ]);
  });
});
