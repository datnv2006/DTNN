import { emptyDiagram, newProcessKey } from './empty-diagram';

describe('empty-diagram', () => {
  it('newProcessKey() sinh mã QT_yyyyMMdd_HHmmss theo giờ máy', () => {
    expect(newProcessKey(new Date(2026, 9, 6, 9, 5, 7))).toBe('QT_20261006_090507');
  });

  it('emptyDiagram() gắn mã vào cả process lẫn plane — không còn Process_1 cố định', () => {
    const xml = emptyDiagram('QT_20261006_090507');
    expect(xml).toContain('<bpmn:process id="QT_20261006_090507"');
    expect(xml).toContain('bpmnElement="QT_20261006_090507"');
    expect(xml).not.toContain('Process_1');
  });
});
