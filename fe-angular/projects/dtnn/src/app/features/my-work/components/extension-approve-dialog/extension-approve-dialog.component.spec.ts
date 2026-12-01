import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import type { ExtensionRequest } from '../../dto/my-work.dto';
import { ExtensionApproveDialogComponent } from './extension-approve-dialog.component';

/** Popup Phê duyệt gia hạn thực hiện (md quyet-dinh-xuat-giao-nhiem-vu.md §6.4, BR9d). */
describe('ExtensionApproveDialogComponent', () => {
  const request: ExtensionRequest = {
    docExtensionRequestId: 5,
    docHeaderId: 1,
    docNo: 'QD-1',
    orgName: 'Chi cục A',
    reason: 'Bão',
    requestStatus: 'PENDING',
    proposedDate: '2026-10-20',
    currentDeadline: '2026-10-09',
  };

  const create = (override: Partial<ExtensionRequest> = {}) => {
    TestBed.configureTestingModule({ imports: [ExtensionApproveDialogComponent], providers: [provideTranslateService()] });
    const fixture = TestBed.createComponent(ExtensionApproveDialogComponent);
    fixture.componentRef.setInput('request', { ...request, ...override });
    fixture.detectChanges();
    return fixture.componentInstance;
  };

  it('mặc định ngày gia hạn là hạn đã xin và phê duyệt được khi sau hạn hiện tại', () => {
    const dialog = create();

    expect(dialog.endDate()).toBe('2026-10-20');
    expect(dialog.canApprove()).toBeTrue();
  });

  it('ngày gia hạn không sau hạn hiện tại thì không phê duyệt được', () => {
    const dialog = create({ proposedDate: '2026-10-09' });

    expect(dialog.endDateValid()).toBeFalse();
    expect(dialog.canApprove()).toBeFalse();
  });

  it('không có hạn đề xuất thì phải chọn ngày mới phê duyệt được', () => {
    const dialog = create({ proposedDate: null });

    expect(dialog.canApprove()).toBeFalse();
    dialog.handleEndDateInput({ target: { value: '2026-11-01' } } as unknown as Event);
    expect(dialog.canApprove()).toBeTrue();
  });

  it('từ chối bắt buộc có ý kiến', () => {
    const dialog = create();
    const rejected = jasmine.createSpy('rejected');
    dialog.rejected.subscribe(rejected);

    dialog.reject();
    expect(dialog.canReject()).toBeFalse();
    expect(rejected).not.toHaveBeenCalled();

    dialog.handleCommentInput({ target: { value: ' Chưa đủ căn cứ ' } } as unknown as Event);
    dialog.reject();
    expect(rejected).toHaveBeenCalledWith({ approvedEndDate: null, comment: 'Chưa đủ căn cứ' });
  });

  it('phê duyệt gửi ngày gia hạn, ý kiến để trống thì gửi null', () => {
    const dialog = create();
    const approved = jasmine.createSpy('approved');
    dialog.approved.subscribe(approved);

    dialog.approve();

    expect(approved).toHaveBeenCalledWith({ approvedEndDate: '2026-10-20', comment: null });
  });

  it('đang gọi BE thì khoá cả hai nút', () => {
    TestBed.configureTestingModule({ imports: [ExtensionApproveDialogComponent], providers: [provideTranslateService()] });
    const fixture = TestBed.createComponent(ExtensionApproveDialogComponent);
    fixture.componentRef.setInput('request', request);
    fixture.componentRef.setInput('busy', true);
    fixture.detectChanges();

    expect(fixture.componentInstance.canApprove()).toBeFalse();
    expect(fixture.componentInstance.canReject()).toBeFalse();
  });
});
