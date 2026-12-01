import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of, Subject, throwError } from 'rxjs';
import { ApDomain } from '../../category/ap-domain/dto/ap-domain.dto';
import { ApDomainService } from '../../category/ap-domain/services/ap-domain.service';
import { ProcessListFacade } from './process-list.facade';
import { ProcessListService } from './services/process-list.service';
import { ProcessListStore } from './store/process-list.store';

/**
 * Khoá 3 lỗi đã sửa 02/10:
 *  - paginator phát `currentPage` 1-based, store giữ 0-based (bấm trang 2 từng gửi `page: 3`);
 *  - `destroy()` phải xoá điều kiện lọc (facade ở providers route sống qua lần rời màn);
 *  - Quay lại từ designer không tự bắn API (màn danh sách dựng lại đã gọi `init()`).
 */
describe('ProcessListFacade', () => {
  let facade: ProcessListFacade;
  let store: ProcessListStore;
  let service: jasmine.SpyObj<ProcessListService>;
  let apDomain: jasmine.SpyObj<ApDomainService>;

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10, numberOfElements: 0 };

  beforeEach(() => {
    service = jasmine.createSpyObj<ProcessListService>('ProcessListService', ['search', 'delete', 'deploy', 'getByProcessKey']);
    service.search.and.returnValue(of(emptyPage));
    apDomain = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['getByTypeActive']);
    apDomain.getByTypeActive.and.returnValue(of([]));

    TestBed.configureTestingModule({
      providers: [
        ProcessListStore,
        ProcessListFacade,
        { provide: ProcessListService, useValue: service },
        { provide: ApDomainService, useValue: apDomain },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: Router, useValue: jasmine.createSpyObj('Router', ['navigate']) },
        {
          provide: TranslateService,
          useValue: { instant: (key: string) => key, onLangChange: new Subject() },
        },
      ],
    });

    facade = TestBed.inject(ProcessListFacade);
    store = TestBed.inject(ProcessListStore);
  });

  it('init() gửi trang 1 cho backend', () => {
    facade.init();

    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
  });

  it('changePage() trừ 1 từ currentPage 1-based của paginator', () => {
    facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

    expect(store.getCurrentPage()).toBe(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(2);
    expect(service.search.calls.mostRecent().args[0].pageSize).toBe(20);
  });

  it('changePage() đổi số dòng/trang thì về trang đầu, không nhảy trang 2', () => {
    facade.changePage({ currentPage: 1, recordPerPage: 50 } as never);

    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
  });

  it('destroy() xoá điều kiện lọc — vào lại màn không lọc theo từ khoá cũ', () => {
    facade.search({ code: 'NHAP' });
    facade.destroy();
    facade.init();

    expect(facade.criteria()).toEqual({});
    expect(service.search.calls.mostRecent().args[0].code).toBeUndefined();
  });

  it('search() chuyển từ khoá tìm nhanh xuống service, về trang 1', () => {
    facade.changePage({ currentPage: 3, recordPerPage: 10 } as never);
    facade.search({ keyword: 'NHAP', draftStatus: 'DRAFT' });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.keyword).toBe('NHAP');
    expect(params.draftStatus).toBe('DRAFT');
    expect(params.page).toBe(1);
  });

  it('destroy() xoá cả từ khoá tìm nhanh', () => {
    facade.search({ keyword: 'NHAP' });
    facade.destroy();

    expect(facade.criteria().keyword).toBeUndefined();
  });

  it('backToList() không tự gọi search', () => {
    facade.backToList();

    expect(service.search).not.toHaveBeenCalled();
  });

  describe('Xóa', () => {
    const descOf = (draftStatus: 'DRAFT' | 'MODIFIED' | 'PUBLISHED') => {
      const dialog = TestBed.inject(CommonDialogService) as jasmine.SpyObj<CommonDialogService>;
      dialog.openDialog.and.returnValue(of(false));
      facade.confirmDelete({ id: 1, processKey: 'QT_1', name: 'Import', draftStatus });
      return (dialog.openDialog.calls.mostRecent().args[1] as { description: string }).description;
    };

    it('nháp chưa đồng bộ: không nói "ngừng áp dụng" (tester 08/10)', () => {
      expect(descOf('DRAFT')).toBe('workflow.message.deleteConfirmDraft');
    });

    it('đã đồng bộ / có thay đổi: cảnh báo ngừng áp dụng', () => {
      expect(descOf('PUBLISHED')).toBe('workflow.message.deleteConfirm');
      expect(descOf('MODIFIED')).toBe('workflow.message.deleteConfirm');
    });
  });

  describe('Đồng bộ', () => {
    const row = { id: 1, processKey: 'NHAP_LTM', name: 'Nhập LTM' };
    /** Sơ đồ hợp lệ tối thiểu, kiểu XML không tiền tố như các quy trình seed. */
    const validXml = `<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"><process id="NHAP_LTM">
      <startEvent id="s"/><endEvent id="e"/><sequenceFlow id="f" sourceRef="s" targetRef="e"/></process></definitions>`;

    beforeEach(() => {
      service.getByProcessKey.and.returnValue(of({ ...row, bpmnXml: validXml }) as never);
    });

    it('chỉ bật khi chưa đồng bộ (DRAFT/MODIFIED), tắt khi PUBLISHED', () => {
      expect(facade.canDeploy({ ...row, draftStatus: 'DRAFT' })).toBeTrue();
      expect(facade.canDeploy({ ...row, draftStatus: 'MODIFIED' })).toBeTrue();
      expect(facade.canDeploy({ ...row, draftStatus: 'PUBLISHED' })).toBeFalse();
    });

    it('gọi deploy theo processKey rồi nạp lại danh sách để lấy trạng thái thật từ BE', () => {
      service.deploy.and.returnValue(of({ id: 'd1', key: 'NHAP_LTM', name: 'Nhập LTM', version: 1 }));

      facade.deploy({ ...row, draftStatus: 'DRAFT' });

      expect(service.deploy).toHaveBeenCalledOnceWith({ processKey: 'NHAP_LTM', originalKey: 'NHAP_LTM' });
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(facade.deployingKey()).toBeUndefined();
    });

    it('dòng PUBLISHED thì không gọi API', () => {
      facade.deploy({ ...row, draftStatus: 'PUBLISHED' });

      expect(service.deploy).not.toHaveBeenCalled();
    });

    it('đang đồng bộ thì tắt nút, chặn bấm lần 2', () => {
      const pending = new Subject<never>();
      service.deploy.and.returnValue(pending);

      facade.deploy({ ...row, draftStatus: 'DRAFT' });
      facade.deploy({ ...row, draftStatus: 'DRAFT' });

      expect(service.deploy).toHaveBeenCalledTimes(1);
      expect(facade.canDeploy({ ...row, processKey: 'KHAC', draftStatus: 'DRAFT' })).toBeFalse();
    });

    it('sơ đồ đã lưu còn lỗi (nhóm khai Loại chứng từ khác điều kiện mũi tên) ⇒ chặn, không gọi deploy', () => {
      const badXml = `<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
        xmlns:flowable="http://flowable.org/bpmn"><bpmn:process id="NHAP_LTM">
        <bpmn:startEvent id="s"/><bpmn:exclusiveGateway id="g" name="Loại chứng từ?"/>
        <bpmn:subProcess id="sp" name="Quyết định nhập hàng">
          <bpmn:extensionElements><flowable:properties><flowable:property name="docType" value="QDKKC"/></flowable:properties></bpmn:extensionElements>
          <bpmn:startEvent id="is"/><bpmn:endEvent id="ie"/><bpmn:sequenceFlow id="if" sourceRef="is" targetRef="ie"/>
        </bpmn:subProcess>
        <bpmn:subProcess id="sp2" name="Lệnh nhập kho"><bpmn:startEvent id="is2"/><bpmn:endEvent id="ie2"/>
          <bpmn:sequenceFlow id="if2" sourceRef="is2" targetRef="ie2"/></bpmn:subProcess>
        <bpmn:endEvent id="e"/>
        <bpmn:sequenceFlow id="f0" sourceRef="s" targetRef="g"/>
        <bpmn:sequenceFlow id="f1" sourceRef="g" targetRef="sp"><bpmn:conditionExpression>\${docTypeCode == 'QDNH'}</bpmn:conditionExpression></bpmn:sequenceFlow>
        <bpmn:sequenceFlow id="f2" sourceRef="g" targetRef="sp2"/>
        <bpmn:sequenceFlow id="f3" sourceRef="sp" targetRef="e"/><bpmn:sequenceFlow id="f4" sourceRef="sp2" targetRef="e"/>
        </bpmn:process></bpmn:definitions>`;
      service.getByProcessKey.and.returnValue(of({ ...row, bpmnXml: badXml }) as never);
      const dialog = TestBed.inject(CommonDialogService) as jasmine.SpyObj<CommonDialogService>;
      dialog.openDialog.and.returnValue(of(false));

      facade.deploy({ ...row, draftStatus: 'MODIFIED' });

      expect(service.deploy).not.toHaveBeenCalled();
      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
      const description = (dialog.openDialog.calls.mostRecent().args[1] as { description: string }).description;
      expect(description).toContain('workflow.validate.groupDocTypeMismatch');
      expect(facade.deployingKey()).toBeUndefined();
    });

    it('engine từ chối: báo lỗi, mở lại nút, không nạp lại danh sách', () => {
      service.deploy.and.returnValue(throwError(() => ({ error: { message: 'XML lỗi' } })));
      const toast = TestBed.inject(ToastService) as jasmine.SpyObj<ToastService>;

      facade.deploy({ ...row, draftStatus: 'MODIFIED' });

      expect(toast.error).toHaveBeenCalledWith('XML lỗi');
      expect(facade.deployingKey()).toBeUndefined();
      expect(service.search).not.toHaveBeenCalled();
    });
  });

  it('statusOptions dùng danh sách dự phòng khi AP_DOMAIN rỗng', () => {
    facade.init();

    expect(facade.statusOptions().map((o) => o.value)).toEqual(['DRAFT', 'MODIFIED', 'PUBLISHED']);
    expect(facade.statusOptions()[0].label).toBe('workflow.status.DRAFT');
  });

  it('statusOptions khử trùng khi AP_DOMAIN có 2 dòng cùng value (dữ liệu thêm tay)', () => {
    apDomain.getByTypeActive.and.returnValue(
      of([
        { code: 'DRAFT', value: 'DRAFT' },
        { code: 'MODIFIED', value: 'MODIFIED' },
        { code: 'PUBLISHED', value: 'PUBLISHED' },
        { code: 'fdfa', value: 'PUBLISHED' },
      ] as ApDomain[]),
    );

    facade.init();

    expect(facade.statusOptions().map((o) => o.value)).toEqual(['DRAFT', 'MODIFIED', 'PUBLISHED']);
  });
});
