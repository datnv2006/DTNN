import { signal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { PRESERVATION_CRITERIA_STATUS_OPTIONS } from '../../constants/preservation-criteria.const';
import { PreservationCriteriaListComponent } from './preservation-criteria-list.component';

describe('PreservationCriteriaListComponent: trạng thái lấy từ CATSTATUS', () => {
  function build(statusResult: unknown) {
    const list: any = Object.create(PreservationCriteriaListComponent.prototype);
    list.loaiChiTieuOptions = signal([]);
    list.loaiKiemTraOptions = signal([]);
    list.statusOptions = signal(PRESERVATION_CRITERIA_STATUS_OPTIONS);
    list.service = {
      getDomainOptions: (type: string) => (type === 'CATSTATUS' ? statusResult : of([])),
    };
    return list;
  }

  it('dùng nhãn và mã của danh mục dùng chung', () => {
    const list = build(of([{ value: '1', label: 'Hiệu lực' }, { value: '0', label: 'Ngưng hiệu lực' }]));

    list.loadDomainFilterOptions();

    expect(list.statusOptions()).toEqual([
      { value: 1, label: 'Hiệu lực' },
      { value: 0, label: 'Ngưng hiệu lực' },
    ]);
  });

  it('danh mục rỗng, lỗi hoặc mã không phải số thì giữ hai giá trị mặc định', () => {
    for (const result of [of([]), throwError(() => new Error('x')), of([{ value: 'HL', label: 'Hiệu lực' }])]) {
      const list = build(result);

      list.loadDomainFilterOptions();

      expect(list.statusOptions()).toEqual(PRESERVATION_CRITERIA_STATUS_OPTIONS);
    }
  });
});
