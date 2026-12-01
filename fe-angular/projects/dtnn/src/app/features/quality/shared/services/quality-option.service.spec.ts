import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { QualityOptionService } from './quality-option.service';

describe('QualityOptionService.regulationTypes', () => {
  const load = (content: Record<string, unknown>[]) => {
    TestBed.configureTestingModule({
      providers: [
        QualityOptionService,
        { provide: AppHttpApiService, useValue: { post: () => of({ content, totalElements: content.length }) } },
      ],
    });
    let options: { value: number; label: string }[] = [];
    TestBed.inject(QualityOptionService)
      .regulationTypes()
      .subscribe((value) => (options = value));
    return options;
  };

  it('nhãn là Số/Ký hiệu văn bản (`symbol`) đúng khóa của RegulationTypeDto — không rơi về số id (md 21/10)', () => {
    const options = load([{ id: 11, docCode: 'VB-01', symbol: 'QCVN 06:2019/BTC', docName: 'Quy chuẩn gạo' }]);

    expect(options).toEqual([{ value: 11, label: 'QCVN 06:2019/BTC' }]);
  });

  it('thiếu symbol thì lấy docCode, thiếu cả hai thì lấy docName, không có gì mới hiện id', () => {
    const options = load([
      { id: 1, docCode: 'TC-02', symbol: null, docName: 'Tên văn bản' },
      { id: 2, symbol: '  ', docName: 'Chỉ có tên' },
      { id: 3 },
    ]);

    expect(options.map((option) => option.label)).toEqual(['TC-02', 'Chỉ có tên', '3']);
  });

  it('vẫn đọc được tên khóa cũ của bản backend khác (regulationCode/code)', () => {
    const options = load([{ id: 4, regulationCode: 'R-4', regulationName: 'Tên' }, { id: 5, code: 'C-5' }]);

    expect(options.map((option) => option.label)).toEqual(['R-4', 'C-5']);
  });

  it('bỏ qua dòng không có id dạng số', () => {
    const options = load([{ symbol: 'X' }, { id: '7', symbol: 'Y' }, { id: 8, symbol: 'Z' }]);

    expect(options).toEqual([{ value: 8, label: 'Z' }]);
  });
});
