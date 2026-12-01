import { signal } from '@angular/core';
import { Observable, catchError, map, of, tap } from 'rxjs';
import type { ApDomainService } from '../../../category/ap-domain/services/ap-domain.service';

/**
 * Biến được dùng trong điều kiện mũi tên (`${...}`).
 *
 * Biến Flowable không có schema: gõ sai tên (`${ypeCode == 'QDNH'}`, `${proved == true}`) vẫn đúng cú
 * pháp, Đồng bộ vẫn qua, nhưng tới lúc hồ sơ chạy qua mũi tên đó engine báo "Unknown property used in
 * expression" và hồ sơ kẹt (tester báo 08/10).
 *
 * Danh mục nằm ở AP_DOMAIN `TYPE = WF_CONDITION_VAR` (hanx chốt 08/10): backend truyền thêm biến mới thì
 * admin thêm 1 dòng danh mục, không sửa code FE. `CODE` = tên biến (phân biệt hoa thường, đúng như
 * backend `vars.put(...)`), `NAME` = mô tả, `VALUE` = ví dụ điều kiện. Không có cột DB nào tên vậy — biến
 * nằm trong `conditionExpression` của BPMN XML, nên TYPE đặt theo khái niệm, có tiền tố `WF_`.
 */
export const CONDITION_VAR_DOMAIN_TYPE = 'WF_CONDITION_VAR';

/**
 * Dự phòng khi AP_DOMAIN chưa seed / API lỗi — đúng các biến backend đang truyền (08/10):
 * config-engine `DocHeaderServiceImpl.processVariables()` + ký/từ chối, report-service
 * `ReportApprovalService`, bpm `TaskFacadeServiceImpl`. Seed tương ứng: `ap-domain-seed.sql` khối WF_CONDITION_VAR.
 */
export const CONDITION_VARIABLES_FALLBACK: readonly string[] = [
  'docHeaderId',
  'docTypeCode',
  'docNo',
  'direction',
  'orgUnitId',
  'inspectionKind',
  'approved',
  'rejectReason',
  'decision',
  'comment',
  'reportInstanceId',
  'reportConfigId',
  'reportCode',
  'orgId',
  'warehouseId',
];

/** Đối tượng sẵn có của Flowable, luôn hợp lệ, vd `${execution.getVariable('inspectionKind') == null}`. */
const BUILT_IN = new Set(['execution']);

/** Từ khoá của ngôn ngữ biểu thức (JUEL) — không phải tên biến. */
const EL_KEYWORDS = new Set([
  'true', 'false', 'null', 'empty', 'not', 'and', 'or', 'eq', 'ne', 'lt', 'gt', 'le', 'ge', 'div', 'mod', 'instanceof',
]);

/**
 * Danh mục đã nạp từ AP_DOMAIN. Để ở mức module (signal) vì validator là hàm thuần, được gọi từ cả
 * designer lẫn màn danh sách — cùng lối với `sign-role-catalog.ts`. Rỗng ⇒ dùng bản dự phòng.
 */
export const conditionVarCatalog = signal<string[]>([]);

/** Danh sách biến đang áp: AP_DOMAIN nếu có, không thì bản dự phòng. */
export function conditionVariables(): readonly string[] {
  const loaded = conditionVarCatalog();
  return loaded.length ? loaded : CONDITION_VARIABLES_FALLBACK;
}

/** Nạp danh mục biến điều kiện. Lỗi API thì nuốt lỗi và giữ bản dự phòng — không chặn thao tác khác. */
export function loadConditionVarCatalog(apDomain: ApDomainService): Observable<void> {
  return apDomain.getByTypeActive(CONDITION_VAR_DOMAIN_TYPE).pipe(
    tap((rows) => conditionVarCatalog.set([...new Set((rows ?? []).map((r) => (r.code ?? '').trim()).filter(Boolean))])),
    map(() => undefined),
    catchError(() => of(undefined)),
  );
}

/**
 * Tên biến lạ trong 1 điều kiện (không trùng lặp, theo thứ tự xuất hiện).
 * Bỏ qua: chuỗi trong nháy, thuộc tính/phương thức sau dấu `.` (`execution.getVariable`), hàm có
 * namespace `ns:fn(...)`.
 */
export function unknownConditionVars(expr: string, known: readonly string[] = conditionVariables()): string[] {
  const allowed = new Set(known);
  const code = expr.replace(/'[^']*'|"[^"]*"/g, "''");
  const unknown: string[] = [];
  for (const m of code.matchAll(/[A-Za-z_]\w*/g)) {
    const name = m[0];
    const before = code.slice(0, m.index).trimEnd();
    const after = code.slice((m.index ?? 0) + name.length);
    const isMember = before.endsWith('.') || before.endsWith(':');
    const isNamespace = /^\s*:\s*[A-Za-z_]\w*\s*\(/.test(after);
    if (isMember || isNamespace || EL_KEYWORDS.has(name) || BUILT_IN.has(name) || allowed.has(name) || unknown.includes(name)) {
      continue;
    }
    unknown.push(name);
  }
  return unknown;
}
