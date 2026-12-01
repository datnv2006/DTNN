import { TestBed } from '@angular/core/testing';
import { DocumentSavedNotifier } from './document-saved-notifier.service';

describe('DocumentSavedNotifier', () => {
  let notifier: DocumentSavedNotifier;

  beforeEach(() => {
    notifier = TestBed.inject(DocumentSavedNotifier);
  });

  it('phát mã loại chứng từ vừa lưu cho người nghe trong cùng tab', () => {
    const received: Array<string | null> = [];
    const sub = notifier.saved$.subscribe((code) => received.push(code));

    notifier.notify('PKTCL');
    notifier.notify(null);
    notifier.notify('');
    sub.unsubscribe();

    expect(received).toEqual(['PKTCL', null, null]);
  });
});
