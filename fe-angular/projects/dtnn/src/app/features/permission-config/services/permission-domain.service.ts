// Danh mục AP_DOMAIN của 2 màn phân quyền dữ liệu (toán tử, combinator, loại đối tượng) — cùng nguồn BE dùng để kiểm lúc lưu
import { inject, Injectable } from '@angular/core';
import { catchError, map, type Observable, of } from 'rxjs';
import { ApDomainService } from '../../category/ap-domain/services/ap-domain.service';
import {
  COMBINATOR_DOMAIN_TYPE,
  DATE_OPERATOR_DOMAIN_TYPE,
  NO_VALUE_OPERATOR_DOMAIN_TYPE,
  RULE_OPERATOR_DOMAIN_TYPE,
  SUBJECT_TYPE_DOMAIN_TYPE,
} from '../constants/permission-config.const';
import type { Combinator, RuleOperator, SubjectType } from '../dto/permission-rule.dto';

export interface PermissionDomainOption<T extends string> {
  value: T;
  label: string;
  description?: string;
}

@Injectable({ providedIn: 'root' })
export class PermissionDomainService {
  private readonly apDomainService = inject(ApDomainService);

  getOperators(): Observable<PermissionDomainOption<RuleOperator>[]> {
    return this.load<RuleOperator>(RULE_OPERATOR_DOMAIN_TYPE);
  }

  getCombinators(): Observable<PermissionDomainOption<Combinator>[]> {
    return this.load<Combinator>(COMBINATOR_DOMAIN_TYPE);
  }

  /** Toán tử không nhập giá trị (isNull, isNotNull, inPermittedWarehouse...) */
  getNoValueOperators(): Observable<RuleOperator[]> {
    return this.loadValues<RuleOperator>(NO_VALUE_OPERATOR_DOMAIN_TYPE);
  }

  /** Toán tử dùng được cho cột DATE/TIMESTAMP */
  getDateOperators(): Observable<RuleOperator[]> {
    return this.loadValues<RuleOperator>(DATE_OPERATOR_DOMAIN_TYPE);
  }

  getSubjectTypes(): Observable<PermissionDomainOption<SubjectType>[]> {
    return this.load<SubjectType>(SUBJECT_TYPE_DOMAIN_TYPE);
  }

  private loadValues<T extends string>(type: string): Observable<T[]> {
    return this.load<T>(type).pipe(map((options) => options.map((opt) => opt.value)));
  }

  /** VALUE là giá trị gửi BE (thiếu thì CODE); gọi lỗi -> rỗng, BE vẫn chặn nên không lưu được giá trị sai */
  private load<T extends string>(type: string): Observable<PermissionDomainOption<T>[]> {
    return this.apDomainService.getByTypeActive(type).pipe(
      map((rows) =>
        (rows ?? []).map((row) => ({
          value: (row.value || row.code) as T,
          label: row.name,
          description: row.description,
        })),
      ),
      catchError(() => of([])),
    );
  }
}
