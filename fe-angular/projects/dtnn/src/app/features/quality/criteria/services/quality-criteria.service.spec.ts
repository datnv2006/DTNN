import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { QualityOptionService } from '../../shared/services/quality-option.service';
import type { QualityCriteriaSet } from '../dto/quality-criteria.dto';
import { QualityCriteriaService } from './quality-criteria.service';

describe('QualityCriteriaService', () => {
  const searchWith = (content: Record<string, unknown>[]): QualityCriteriaSet[] => {
    TestBed.configureTestingModule({
      providers: [
        QualityCriteriaService,
        { provide: AppHttpApiService, useValue: { post: () => of({ content, totalElements: content.length }) } },
        { provide: QualityOptionService, useValue: {} },
        { provide: HttpClient, useValue: {} },
      ],
    });
    let rows: QualityCriteriaSet[] = [];
    TestBed.inject(QualityCriteriaService)
      .search({ page: 1, pageSize: 6 })
      .subscribe((page) => (rows = page.content));
    return rows;
  };

  it('"Người cập nhật": bộ mới tạo chưa qua lần sửa nào thì lấy người tạo, đã sửa thì lấy người sửa lần cuối', () => {
    const rows = searchWith([
      { criteriaSetId: 1, criteriaCode: 'A', criteriaSetName: 'A', status: 1, createdBy: 'hanx', updatedBy: null },
      { criteriaSetId: 2, criteriaCode: 'B', criteriaSetName: 'B', status: 1, createdBy: 'hanx', updatedBy: 'lanh' },
      { criteriaSetId: 3, criteriaCode: 'C', criteriaSetName: 'C', status: 1 },
    ]);

    expect(rows.map((row) => row.updatedBy)).toEqual(['hanx', 'lanh', null]);
  });

  it('map criteriaSetId → id và giữ Mã hàng/trạng thái backend tính', () => {
    const rows = searchWith([{ criteriaSetId: 9, criteriaCode: 'CTH-0001', goodsCode: '0101', status: 0 }]);

    expect(rows[0].id).toBe(9);
    expect(rows[0].goodsCode).toBe('0101');
    expect(rows[0].status).toBe(0);
  });
});
