import { of } from 'rxjs';
import type { SimSignOutcome } from '../../../sim-sign/dto/sim-sign.dto';
import { SIM_SIGN_BASE } from '../../../sim-sign/services/sim-sign-launcher.service';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/** Nút Phê duyệt (và nút duyệt trong popup xem văn bản) ⇒ `onApprove`: ký SIM bật thì màn ký SIM thay popup PIN. */
describe('DynamicDocumentWorkspaceComponent.onApprove (ký số SIM)', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let workspace: any;

  function open(outcome: SimSignOutcome, docHeaderId: number | null = 7, method: 'SIM' | 'REMOTE' | null = 'SIM'): void {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.currentDocHeaderId = () => docHeaderId;
    // Không phải BCKQ chiều xuất (duyệt không ký) ⇒ đi luồng chọn hình thức ký.
    workspace.currentDirection = () => 'import';
    workspace.approvalFlow = { chooseApprove: jasmine.createSpy('chooseApprove').and.returnValue(of(method)) };
    workspace.toastService = { error: jasmine.createSpy('error') };
    workspace.simSign = { sign: jasmine.createSpy('sign').and.returnValue(of(outcome)) };
    workspace.approveWithPin = jasmine.createSpy('approveWithPin');
    workspace.runAction = jasmine.createSpy('runAction');
    workspace.documentDynamicService = { getMinutesById: jasmine.createSpy('getMinutesById').and.returnValue(of({})) };
  }

  it('chứng từ chỉ có REMOTE ⇒ hộp PIN, không mở màn SIM', () => {
    open('disabled', 7, 'REMOTE');
    workspace.onApprove();
    expect(workspace.simSign.sign).not.toHaveBeenCalled();
    expect(workspace.approveWithPin).toHaveBeenCalledOnceWith(7);
    expect(workspace.runAction).not.toHaveBeenCalled();
  });

  it('không chọn được hình thức ⇒ không làm gì', () => {
    open('signed', 7, null);
    workspace.onApprove();
    expect(workspace.simSign.sign).not.toHaveBeenCalled();
    expect(workspace.approveWithPin).not.toHaveBeenCalled();
  });

  it('chọn SIM nhưng SIM chưa bật ⇒ báo lỗi, không PIN', () => {
    open('disabled');
    workspace.onApprove();
    expect(workspace.simSign.sign).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.businessMinutes, id: 7 });
    expect(workspace.toastService.error).toHaveBeenCalledTimes(1);
    expect(workspace.approveWithPin).not.toHaveBeenCalled();
  });

  it('SIM bật + ký xong ⇒ chỉ nạp lại chứng từ (không toast thừa, không PIN)', () => {
    open('signed');
    workspace.onApprove();
    expect(workspace.approveWithPin).not.toHaveBeenCalled();
    expect(workspace.documentDynamicService.getMinutesById).toHaveBeenCalledWith(7);
    expect(workspace.runAction).toHaveBeenCalledTimes(1);
    expect(workspace.runAction.calls.mostRecent().args[1]).toBe('');
  });

  it('SIM bật + người dùng bỏ ký ⇒ không làm gì', () => {
    open('cancelled');
    workspace.onApprove();
    expect(workspace.approveWithPin).not.toHaveBeenCalled();
    expect(workspace.runAction).not.toHaveBeenCalled();
  });

  it('chưa có chứng từ đang mở ⇒ không mở màn ký', () => {
    open('signed', null);
    workspace.onApprove();
    expect(workspace.simSign.sign).not.toHaveBeenCalled();
  });
});
