import { evaluateVisibleWhen, GOODS_GROUP_FIELD_KEY } from './document-field-dependency.util';

/** Nhóm hàng (Lương thực / Muối) của phiếu — mã nhóm đang chọn hoặc `?goodsGroup=`, dùng trong điều kiện ẩn / hiện của cấu hình chứng từ. */
describe('nhóm hàng của phiếu (GOODS_GROUP)', () => {
  it('điều kiện của cấu hình PKTCL: Muối ẩn Loại kiểm tra ngay khi có nhóm; chưa có nhóm thì vẫn hiện', () => {
    const kindVisible = `${GOODS_GROUP_FIELD_KEY} != 'MUOI'`;
    expect(evaluateVisibleWhen(kindVisible, { GOODS_GROUP: 'MUOI' })).toBeFalse();
    expect(evaluateVisibleWhen(kindVisible, { GOODS_GROUP: 'LT' })).toBeTrue();
    expect(evaluateVisibleWhen(kindVisible, {})).toBeTrue();
    expect(evaluateVisibleWhen(`${GOODS_GROUP_FIELD_KEY} = 'MUOI'`, { GOODS_GROUP: 'MUOI' })).toBeTrue();
  });
});
