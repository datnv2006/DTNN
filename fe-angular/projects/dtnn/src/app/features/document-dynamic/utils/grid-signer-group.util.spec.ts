import {
  groupsMissingSigner,
  isSignerExclusiveGrid,
  isSignerGroupGrid,
  missingSignerMessage,
  tickIfFirstOfGroup,
  untickOthersInExclusiveGroup,
  untickOthersInGroup,
} from './grid-signer-group.util';

const person = (name: string, role: string, position: string, tick = '0') => ({
  MEMBER_NAME: name,
  MEMBER_SIGN_ROLE: role,
  MEMBER_POSITION: position,
  IS_SIGNER: tick,
});

describe('grid-signer-group.util', () => {
  describe('isSignerGroupGrid', () => {
    it('bật khi lưới có cả cột tick Người ký và cột ẩn vai ký', () => {
      expect(isSignerGroupGrid([{ fieldKey: 'MEMBER_NAME' }, { fieldKey: 'IS_SIGNER' }, { fieldKey: 'MEMBER_SIGN_ROLE' }])).toBeTrue();
    });

    it('lưới chỉ có cột tick (mọi chứng từ khác) ⇒ tắt, giữ cách chạy cũ', () => {
      expect(isSignerGroupGrid([{ fieldKey: 'MEMBER_NAME' }, { fieldKey: 'IS_SIGNER' }])).toBeFalse();
      expect(isSignerGroupGrid([{ fieldKey: 'MEMBER_SIGN_ROLE' }])).toBeFalse();
      expect(isSignerGroupGrid([])).toBeFalse();
      expect(isSignerGroupGrid(null)).toBeFalse();
    });
  });

  describe('untickOthersInGroup', () => {
    it('tick người mới ⇒ bỏ tick người cùng vai, giữ tick vai khác', () => {
      const keeper1 = person('a', 'KEEPER', 'Thủ kho', '1');
      const keeper2 = person('b', 'KEEPER', 'Thủ kho (demo)', '1');
      const tech = person('c', 'PRESERV_TECH', 'Kỹ thuật viên bảo quản', '1');
      untickOthersInGroup([keeper1, keeper2, tech], keeper2);
      expect(keeper1.IS_SIGNER).toBe('0');
      expect(keeper2.IS_SIGNER).toBe('1');
      expect(tech.IS_SIGNER).toBe('1');
    });

    it('dòng chưa có vai không bỏ tick ai', () => {
      const keeper = person('a', 'KEEPER', 'Thủ kho', '1');
      const noRole = person('x', '', '', '1');
      untickOthersInGroup([keeper, noRole], noRole);
      expect(keeper.IS_SIGNER).toBe('1');
    });

    it('Trưởng điểm kho và Phó trưởng điểm kho cùng vai ⇒ chỉ 1 người ký', () => {
      const head = person('a', 'SITE_HEAD', 'Trưởng điểm kho', '1');
      const deputy = person('b', 'SITE_HEAD', 'Phó trưởng điểm kho', '1');
      untickOthersInGroup([head, deputy], deputy);
      expect(head.IS_SIGNER).toBe('0');
    });
  });

  describe('tickIfFirstOfGroup', () => {
    it('người đầu tiên của vai được tick', () => {
      const keeper = person('a', 'KEEPER', 'Thủ kho');
      expect(tickIfFirstOfGroup([keeper], keeper)).toBeTrue();
      expect(keeper.IS_SIGNER).toBe('1');
    });

    it('vai đã có người tick thì không tick thêm', () => {
      const first = person('a', 'KEEPER', 'Thủ kho', '1');
      const second = person('b', 'KEEPER', 'Thủ kho');
      expect(tickIfFirstOfGroup([first, second], second)).toBeFalse();
      expect(second.IS_SIGNER).toBe('0');
    });

    it('chưa có vai hoặc chưa có họ tên thì không tick', () => {
      const noRole = person('a', '', '');
      const noName = person('', 'KEEPER', 'Thủ kho');
      expect(tickIfFirstOfGroup([noRole, noName], noRole)).toBeFalse();
      expect(tickIfFirstOfGroup([noRole, noName], noName)).toBeFalse();
    });
  });

  describe('groupsMissingSigner', () => {
    it('trả tên chức vụ của vai có người mà chưa ai tick, theo thứ tự xuất hiện', () => {
      const rows = [
        person('a', 'KEEPER', 'Thủ kho', '1'),
        person('b', 'PRESERV_TECH', 'Kỹ thuật viên bảo quản'),
        person('c', 'SITE_HEAD', 'Trưởng điểm kho'),
        person('d', 'SITE_HEAD', 'Phó trưởng điểm kho'),
      ];
      expect(groupsMissingSigner(rows)).toEqual(['Kỹ thuật viên bảo quản', 'Trưởng điểm kho']);
    });

    it('đủ mỗi vai 1 người tick ⇒ rỗng; bảng trống hoặc dòng chưa chọn người ⇒ rỗng', () => {
      expect(groupsMissingSigner([person('a', 'KEEPER', 'Thủ kho', '1'), person('b', 'SITE_HEAD', 'Trưởng điểm kho', '1')])).toEqual([]);
      expect(groupsMissingSigner([])).toEqual([]);
      expect(groupsMissingSigner([person('', 'KEEPER', 'Thủ kho')])).toEqual([]);
    });

    it('người chưa có vai ký không bị đòi tick', () => {
      expect(groupsMissingSigner([person('a', '', 'Nhân viên')])).toEqual([]);
    });
  });

  describe('chế độ chỉ loại trừ (BBBGM)', () => {
    const lab = (name: string, position: string, tick = '0', group = '') => ({
      MEMBER_NAME: name,
      MEMBER_POSITION: position,
      MEMBER_SIGN_GROUP: group,
      IS_SIGNER: tick,
    });

    it('chỉ bật khi lưới có cột nhóm "chỉ loại trừ" và không có cột vai ký của chế độ đầy đủ', () => {
      expect(isSignerExclusiveGrid([{ fieldKey: 'IS_SIGNER' }, { fieldKey: 'MEMBER_SIGN_GROUP' }])).toBeTrue();
      expect(isSignerExclusiveGrid([{ fieldKey: 'IS_SIGNER' }])).toBeFalse();
      expect(isSignerExclusiveGrid([{ fieldKey: 'MEMBER_SIGN_GROUP' }])).toBeFalse();
      expect(
        isSignerExclusiveGrid([{ fieldKey: 'IS_SIGNER' }, { fieldKey: 'MEMBER_SIGN_GROUP' }, { fieldKey: 'MEMBER_SIGN_ROLE' }]),
      ).toBeFalse();
      expect(isSignerExclusiveGrid(null)).toBeFalse();
    });

    it('nhóm theo chức danh nhập tay (không phân biệt hoa thường, bỏ khoảng trắng thừa), chức danh khác giữ nguyên tick', () => {
      const a = lab('a', 'Trưởng phòng', '1');
      const b = lab('b', '  trưởng   PHÒNG ', '1');
      const c = lab('c', 'Chuyên viên', '1');
      untickOthersInExclusiveGroup([a, b, c], b);
      expect(a.IS_SIGNER).toBe('0');
      expect(b.IS_SIGNER).toBe('1');
      expect(c.IS_SIGNER).toBe('1');
    });

    it('có vai ký thì nhóm theo vai, dù chức vụ viết khác nhau', () => {
      const keeper1 = lab('a', 'Thủ kho', '1', 'KEEPER');
      const keeper2 = lab('b', 'Thủ kho (demo)', '1', 'KEEPER');
      const head = lab('c', 'Trưởng điểm kho', '1', 'SITE_HEAD');
      untickOthersInExclusiveGroup([keeper1, keeper2, head], keeper2);
      expect(keeper1.IS_SIGNER).toBe('0');
      expect(head.IS_SIGNER).toBe('1');
    });

    it('dòng chưa có chức vụ / chức danh không bỏ tick ai; không tự tick và không báo thiếu người ký', () => {
      const withTick = lab('a', 'Trưởng phòng', '1');
      const noPos = lab('x', '', '1');
      untickOthersInExclusiveGroup([withTick, noPos], noPos);
      expect(withTick.IS_SIGNER).toBe('1');
      const lone = lab('b', 'Kế toán', '0');
      expect(tickIfFirstOfGroup([lone], lone)).toBeFalse();
      expect(groupsMissingSigner([lone])).toEqual([]);
    });
  });

  it('missingSignerMessage đúng chữ md và bỏ số thứ tự đầu tên bảng', () => {
    expect(missingSignerMessage('Thủ kho', '2. Đại diện Điểm kho')).toBe(
      'Vui lòng chọn Người ký cho chức vụ Thủ kho ở bảng Đại diện Điểm kho (mỗi chức vụ 1 người ký).',
    );
  });
});
