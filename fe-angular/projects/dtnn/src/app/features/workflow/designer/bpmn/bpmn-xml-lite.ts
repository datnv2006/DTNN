/**
 * Đọc BPMN XML thành cây object TỐI GIẢN cùng hình dạng business object của bpmn-moddle — đủ cho
 * {@link validateDiagram} và `readStepConfig`, không cần nạp bpmn-js.
 *
 * Vì sao: lệnh Đồng bộ ở MÀN DANH SÁCH phải kiểm sơ đồ như designer (trước đây bỏ qua ⇒ nhóm khai sai Loại
 * chứng từ vẫn đồng bộ được, tester báo 07/10). Màn danh sách không nạp bpmn-js (~1.7MB, xem `@defer` ở
 * process-page) và `bpmn-moddle` không phải dependency trực tiếp (pnpm không hoist) ⇒ đọc bằng DOMParser.
 *
 * Chỉ dựng những gì validator đọc: `$type`, `id`, `name`, `flowElements`, `sourceRef`/`targetRef` (object),
 * `conditionExpression.body`, `default`, `extensionElements` (khối `flowable:properties`).
 */
const BPMN_NS = 'http://www.omg.org/spec/BPMN/20100524/MODEL'; // NOSONAR typescript:S5332 — URI namespace XML chuẩn BPMN, không phải URL gọi mạng
const FLOWABLE_NS = 'http://flowable.org/bpmn'; // NOSONAR typescript:S5332 — URI namespace XML chuẩn Flowable, không phải URL gọi mạng
/** Phần tử con của process/subProcess KHÔNG phải flow element. */
const NOT_FLOW_ELEMENT = new Set(['extensionElements', 'documentation', 'laneSet', 'ioSpecification', 'property',
  'dataInputAssociation', 'dataOutputAssociation', 'multiInstanceLoopCharacteristics', 'standardLoopCharacteristics']);

export function parseBpmnLite(xml: string): any {
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length) {
    throw new Error('BPMN XML không đọc được');
  }
  const processes = bpmnChildren(doc.documentElement).filter((e) => e.localName === 'process').map(toContainer);
  return { rootElements: processes };
}

function bpmnChildren(el: Element): Element[] {
  return Array.from(el.children).filter((c) => c.namespaceURI === BPMN_NS);
}

function base(el: Element): any {
  return {
    // moddle viết hoa chữ đầu: `bpmn:Process`, `bpmn:SubProcess`, `bpmn:SequenceFlow`…
    $type: `bpmn:${el.localName.charAt(0).toUpperCase()}${el.localName.slice(1)}`,
    id: el.getAttribute('id') ?? '',
    name: el.getAttribute('name') ?? undefined,
    extensionElements: readExtensions(el),
  };
}

/** process / subProcess: dựng flowElements rồi nối sourceRef/targetRef/default theo id trong CÙNG vùng chứa. */
function toContainer(el: Element): any {
  const node = base(el);
  const byId = new Map<string, any>();
  const children = bpmnChildren(el).filter((c) => !NOT_FLOW_ELEMENT.has(c.localName));
  const flowElements = children.map((c) => {
    const child = c.localName === 'subProcess' ? toContainer(c) : base(c);
    if (c.localName === 'sequenceFlow') {
      const cond = bpmnChildren(c).find((x) => x.localName === 'conditionExpression');
      child.conditionExpression = cond ? { body: cond.textContent ?? '' } : undefined;
    }
    byId.set(child.id, child);
    return { el: c, child };
  });
  for (const { el: c, child } of flowElements) {
    if (c.localName === 'sequenceFlow') {
      child.sourceRef = byId.get(c.getAttribute('sourceRef') ?? '');
      child.targetRef = byId.get(c.getAttribute('targetRef') ?? '');
    }
    const def = c.getAttribute('default');
    if (def) {
      child.default = byId.get(def);
    }
  }
  node.flowElements = flowElements.map((f) => f.child);
  return node;
}

/** `<extensionElements><flowable:properties><flowable:property name value/>` → hình dạng moddle. */
function readExtensions(el: Element): any {
  const ext = bpmnChildren(el).find((c) => c.localName === 'extensionElements');
  if (!ext) {
    return undefined;
  }
  const values = Array.from(ext.children)
    .filter((c) => c.namespaceURI === FLOWABLE_NS && c.localName === 'properties')
    .map((props) => ({
      $type: 'flowable:Properties',
      values: Array.from(props.children)
        .filter((p) => p.localName === 'property')
        .map((p) => ({ name: p.getAttribute('name') ?? '', value: p.getAttribute('value') ?? '' })),
    }));
  return { values };
}
