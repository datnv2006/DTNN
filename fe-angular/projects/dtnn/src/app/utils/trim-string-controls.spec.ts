import { FormControl, FormGroup } from '@angular/forms';
import { trimStringControls } from './trim-string-controls';

describe('trimStringControls', () => {
  it('trim ô chuỗi và ghi ngược lên form, giữ nguyên ô không phải chuỗi', () => {
    const form = new FormGroup({
      code: new FormControl('  KG '),
      name: new FormControl('   '),
      status: new FormControl<number | null>(1),
      empty: new FormControl<string | null>(null),
    });

    trimStringControls(form);

    expect(form.getRawValue()).toEqual({ code: 'KG', name: '', status: 1, empty: null });
  });

  it('không bắn valueChanges khi trim', () => {
    const form = new FormGroup({ code: new FormControl(' A ') });
    const spy = jasmine.createSpy('valueChanges');
    form.valueChanges.subscribe(spy);

    trimStringControls(form);

    expect(form.controls.code.value).toBe('A');
    expect(spy).not.toHaveBeenCalled();
  });
});
