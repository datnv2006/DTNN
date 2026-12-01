import { makeNode, nextDocumentStep } from './process-tree.util';
import type { ProcessTreeNode } from './dto/process-tree.dto';

describe('Bước chứng từ tiếp theo', () => {
  const node = (id: string, kind: ProcessTreeNode['kind'], children: ProcessTreeNode[] = []) =>
    makeNode({ id, kind, children, label: id, level: 1, circleText: '' });
  it('từ bản ghi con đi sang bước tiếp theo, không đi sang bản ghi khác của cùng bước', () => {
    const next = node('lay-mau', 'doc');
    const tree = [node('hn', 'branch', [node('ktcl', 'group', [node('ho-so', 'doc', [node('record-1', 'record'), node('record-2', 'record')]), next])])];
    expect(nextDocumentStep(tree, 'record-1')).toBe(next);
  });
  it('bước cuối của một nhánh không chuyển sang nhánh Chi cục khác', () => {
    const tree = [node('hn', 'branch', [node('last', 'doc')]), node('hp', 'branch', [node('other', 'doc')])];
    expect(nextDocumentStep(tree, 'last')).toBeNull();
    expect(nextDocumentStep(tree, 'unknown')).toBeNull();
  });
});
