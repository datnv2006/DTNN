import { buildParamGridColumns } from './param-option-grid';

describe('buildParamGridColumns', () => {
  it('ghép cột / tiêu đề / độ rộng theo vị trí, tên cột khớp hoa thường theo dòng mẫu', () => {
    const columns = buildParamGridColumns('code, name', 'Mã,Tên', '100,200', { CODE: 'KV01', NAME: 'Khu vực I' });

    expect(columns).toEqual([
      { key: 'CODE', header: 'Mã', width: '100px' },
      { key: 'NAME', header: 'Tên', width: '200px' },
    ]);
  });

  it('thiếu tiêu đề ⇒ dùng tên cột; độ rộng rỗng / không phải số px dương ⇒ tự giãn', () => {
    const columns = buildParamGridColumns('A,B,C,D,E,F', 'Cột A', ',abc,-5,0x20,50%,0');

    expect(columns.map((c) => c.header)).toEqual(['Cột A', 'B', 'C', 'D', 'E', 'F']);
    expect(columns.every((c) => c.width === null)).toBeTrue();
  });

  it('độ rộng nhận cả `120` lẫn `120px`, số thập phân', () => {
    expect(buildParamGridColumns('A,B,C', null, '120,80PX,90.5').map((c) => c.width)).toEqual(['120px', '80px', '90.5px']);
  });

  it('cột rỗng giữa chuỗi bị bỏ nhưng tiêu đề / độ rộng KHÔNG trượt vị trí', () => {
    const columns = buildParamGridColumns('A,,C', 'Một,Hai,Ba', '10,20,30');

    expect(columns).toEqual([
      { key: 'A', header: 'Một', width: '10px' },
      { key: 'C', header: 'Ba', width: '30px' },
    ]);
  });

  it('không khai cột ⇒ không có lưới', () => {
    expect(buildParamGridColumns(null, 'Mã', '100')).toEqual([]);
    expect(buildParamGridColumns(' , ', null, null)).toEqual([]);
  });
});
