import { signal } from '@angular/core';
import { Subject, throwError } from 'rxjs';
import type { DocHeaderDto } from '../../dto/document-dynamic.dto';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/** Nhánh đã Kết thúc nhập hàng ⇒ ẩn Hủy văn bản (quy-uoc-ql-nk.md §4): `/render` không mang cờ, đọc từ chi tiết. */
describe('DynamicDocumentWorkspaceComponent.loadCancelLock (khoá Hủy theo nhánh)', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let workspace: any;
  let detail$: Subject<DocHeaderDto>;

  function open(status: string | null, opts: { requireApproval?: boolean; readOnly?: boolean } = {}): void {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    detail$ = new Subject<DocHeaderDto>();
    workspace.cancelLocked = signal(true);
    workspace.approvalStatus = signal(status);
    workspace.requireApproval = signal(opts.requireApproval ?? true);
    workspace.readOnlyRecord = signal(opts.readOnly ?? false);
    workspace.formRenderSeq = 3;
    workspace.selectedDoc = { code: 'PNK' };
    workspace.renderedDoc = { docHeaderId: 9 };
    workspace.recordId = signal('9');
    workspace.cdr = { detectChanges: jasmine.createSpy('detectChanges') };
    workspace.documentDynamicService = {
      getMinutesById: jasmine.createSpy('getMinutesById').and.returnValue(detail$),
    };
  }

  it('Đã duyệt: hỏi chi tiết, BE báo cancelLocked ⇒ khoá Hủy', () => {
    open('DaDuyet');
    workspace.loadCancelLock(3, 'PNK', 9);
    expect(workspace.cancelLocked()).toBeFalse();
    expect(workspace.documentDynamicService.getMinutesById).toHaveBeenCalledOnceWith(9);
    detail$.next({ docHeaderId: 9, cancelLocked: true });
    expect(workspace.cancelLocked()).toBeTrue();
  });

  it('Chờ duyệt, nhánh chưa kết thúc ⇒ không khoá', () => {
    open('ChoDuyet');
    workspace.loadCancelLock(3, 'PNK', 9);
    detail$.next({ docHeaderId: 9, cancelLocked: false });
    expect(workspace.cancelLocked()).toBeFalse();
  });

  it('Dự thảo / không trình ký / chỉ xem / chưa lưu ⇒ không gọi BE, không khoá', () => {
    for (const [status, opts, id] of [
      ['DuThao', {}, 9],
      ['DaDuyet', { requireApproval: false }, 9],
      ['DaDuyet', { readOnly: true }, 9],
      ['DaDuyet', {}, null],
    ] as const) {
      open(status, opts);
      workspace.loadCancelLock(3, 'PNK', id);
      expect(workspace.documentDynamicService.getMinutesById).not.toHaveBeenCalled();
      expect(workspace.cancelLocked()).toBeFalse();
    }
  });

  it('kết quả về muộn của bản ghi / lần nạp cũ bị bỏ', () => {
    open('DaDuyet');
    workspace.loadCancelLock(3, 'PNK', 9);
    workspace.formRenderSeq = 4;
    detail$.next({ docHeaderId: 9, cancelLocked: true });
    expect(workspace.cancelLocked()).toBeFalse();
  });

  it('lỗi đọc chi tiết ⇒ để mở (BE vẫn chặn khi bấm Hủy)', () => {
    open('DaDuyet');
    workspace.documentDynamicService.getMinutesById.and.returnValue(throwError(() => new Error('500')));
    workspace.loadCancelLock(3, 'PNK', 9);
    expect(workspace.cancelLocked()).toBeFalse();
  });
});
