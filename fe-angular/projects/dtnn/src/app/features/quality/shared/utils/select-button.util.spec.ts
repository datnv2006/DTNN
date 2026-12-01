import { fakeAsync, tick } from '@angular/core/testing';
import { signal } from '@angular/core';
import { keepSelectButtonValue } from './select-button.util';

describe('keepSelectButtonValue — không cho bỏ chọn nút đang chọn của cmm-selectbutton', () => {
  it('đưa về rỗng ngay rồi đặt lại lựa chọn cũ ở nhịp sau', fakeAsync(() => {
    const view = signal<string | null>('LT');

    keepSelectButtonValue(view, 'LT');
    expect(view()).toBeNull();

    tick();
    expect(view()).toBe('LT');
  }));
});
