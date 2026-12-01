/**
 * Mã quy trình sinh sẵn khi Thêm mới: `QT_yyyyMMdd_HHmmss` theo giờ máy người dùng.
 *
 * Vì sao: mã mặc định cố định `Process_1` làm ai bấm Thêm mới cũng ra cùng một mã ⇒ người sau lưu là
 * báo trùng (đã đồng bộ) hoặc ghi đè bản nháp của người trước (chưa đồng bộ). Mã sinh theo giây chỉ
 * trùng khi 2 người bấm Thêm mới cùng một giây; trường hợp đó vẫn bị chặn khi lưu (BE `wf-draft/create`
 * kiểm trùng, engine kiểm khoá đã có chủ). Bắt đầu bằng chữ cái nên là `NCName` hợp lệ cho BPMN id.
 */
export function newProcessKey(now: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `QT_${now.getFullYear()}${p(now.getMonth() + 1)}${p(now.getDate())}_${p(now.getHours())}${p(now.getMinutes())}${p(now.getSeconds())}`;
}

/** BPMN trống mặc định khi mở modeler mới (1 StartEvent, namespace flowable sẵn sàng). */
export function emptyDiagram(processId: string): string {
  return `<?xml version="1.0" encoding="UTF-8"?>
<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
                  xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI"
                  xmlns:dc="http://www.omg.org/spec/DD/20100524/DC"
                  xmlns:flowable="http://flowable.org/bpmn"
                  id="Definitions_1"
                  targetNamespace="http://bpmn.io/schema/bpmn">
  <bpmn:process id="${processId}" isExecutable="true">
    <bpmn:startEvent id="StartEvent_1" />
  </bpmn:process>
  <bpmndi:BPMNDiagram id="BPMNDiagram_1">
    <bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="${processId}">
      <bpmndi:BPMNShape id="_BPMNShape_StartEvent_2" bpmnElement="StartEvent_1">
        <dc:Bounds x="173" y="102" width="36" height="36" />
      </bpmndi:BPMNShape>
    </bpmndi:BPMNPlane>
  </bpmndi:BPMNDiagram>
</bpmn:definitions>`;
}
