import { TranslateService } from '@ngx-translate/core';
import { DiagramIssue } from './diagram-validator';

/**
 * Danh sách lỗi sơ đồ dạng HTML cho hộp thoại xác nhận (designer và lệnh Đồng bộ ở màn danh sách dùng chung).
 * Tên phần tử là chữ người dùng gõ ⇒ escape trước khi chèn vào HTML.
 */
export function diagramIssuesHtml(translate: TranslateService, issues: DiagramIssue[], introKey: string): string {
  const esc = (v: string) => v.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;');
  const lines = issues.map((i) => {
    const params = Object.fromEntries(Object.entries(i.params).map(([k, v]) => [k, esc(v)]));
    return `• ${translate.instant(i.key, params)}`;
  });
  // Danh sách biến dùng được: hiện 1 lần cuối hộp thoại, không lặp theo từng mũi tên sai biến.
  const varIssue = issues.find((i) => i.key === 'workflow.validate.conditionUnknownVar');
  if (varIssue) {
    lines.push(translate.instant('workflow.validate.conditionVarsHint', { allowed: esc(varIssue.params['allowed'] ?? '') }));
  }
  return [translate.instant(introKey), ...lines].join('<br>');
}
