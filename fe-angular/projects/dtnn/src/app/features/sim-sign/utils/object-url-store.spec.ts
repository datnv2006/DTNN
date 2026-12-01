import { ObjectUrlStore } from './object-url-store';

describe('ObjectUrlStore', () => {
  let create: jasmine.Spy;
  let revoke: jasmine.Spy;

  beforeEach(() => {
    let n = 0;
    create = spyOn(URL, 'createObjectURL').and.callFake(() => `blob:test/${++n}`);
    revoke = spyOn(URL, 'revokeObjectURL');
  });

  it('thu hồi từng URL một lần và bỏ qua URL lạ', () => {
    const store = new ObjectUrlStore();
    const url = store.add(new Blob(['x']));
    store.revoke(url);
    store.revoke(url);
    store.revoke('blob:khac');
    expect(revoke).toHaveBeenCalledOnceWith(url);
  });

  it('revokeAll thu hồi hết', () => {
    const store = new ObjectUrlStore();
    const a = store.add(new Blob(['a']));
    const b = store.add(new Blob(['b']));
    store.revokeAll();
    expect(revoke.calls.allArgs()).toEqual([[a], [b]]);
  });

  it('ảnh về SAU khi đóng kho ⇒ không tạo URL (không có gì để rò)', () => {
    const store = new ObjectUrlStore();
    store.revokeAll();
    expect(store.add(new Blob(['late']))).toBe('');
    expect(create).not.toHaveBeenCalled();
  });
});
