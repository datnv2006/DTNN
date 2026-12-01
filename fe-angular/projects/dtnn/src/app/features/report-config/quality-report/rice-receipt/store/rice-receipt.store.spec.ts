import { TestBed } from '@angular/core/testing';
import { RiceReceiptStore } from './rice-receipt.store';
import { UnitOption } from '../dto/rice-receipt.dto';

describe('RiceReceiptStore', () => {
  let store: RiceReceiptStore;

  const userUnit: UnitOption = {
    value: 121,
    label: 'Chi cục KV I [CCKV1]',
    code: 'CCKV1',
    name: 'Chi cục KV I',
    level: 'BRANCH',
    depth: 0,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [RiceReceiptStore] });
    store = TestBed.inject(RiceReceiptStore);
  });

  it('enables search and create only after the user unit has loaded', () => {
    expect(store.getSearchEnabled()).toBeFalse();
    expect(store.getReportEnabled()).toBeFalse();
    expect(store.getCreateEnabled()).toBeFalse();

    store.setUnits([userUnit]);

    expect(store.getSearchEnabled()).toBeTrue();
    expect(store.getReportEnabled()).toBeFalse();
    expect(store.getCreateEnabled()).toBeTrue();
  });

  it('makes the two report sources exclusive and restores search when both are cleared', () => {
    store.setUnits([userUnit]);
    store.toggleSource('SYSTEM', true);

    expect(store.getSource()).toBe('SYSTEM');
    expect(store.getSearchEnabled()).toBeFalse();
    expect(store.getReportEnabled()).toBeTrue();

    store.toggleSource('SIGNED', true);
    expect(store.getSource()).toBe('SIGNED');

    store.toggleSource('SIGNED', false);
    expect(store.getSource()).toBeNull();
    expect(store.getSearchEnabled()).toBeTrue();
    expect(store.getReportEnabled()).toBeFalse();
  });
});
