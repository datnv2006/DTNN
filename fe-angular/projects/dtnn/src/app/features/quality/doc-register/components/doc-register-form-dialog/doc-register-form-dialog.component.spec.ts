import type { ComponentFixture } from '@angular/core/testing';
import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { Subject, of, throwError } from 'rxjs';
import { QualityFilePreviewDialogComponent } from '../../../shared/components/file-preview-dialog/file-preview-dialog.component';
import type {
  DocRegisterFormDialogData,
  DocRegisterOptions,
  DocRegisterRecord,
  DocRegisterUploadedDocument,
} from '../../dto/doc-register.dto';
import { DocRegisterService, DocRegisterUploadError } from '../../services/doc-register.service';
import { DocRegisterFormDialogComponent } from './doc-register-form-dialog.component';

describe('DocRegisterFormDialogComponent — logic của popup (bỏ template)', () => {
  let service: jasmine.SpyObj<DocRegisterService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let toastService: jasmine.SpyObj<ToastService>;
  let dialogService: jasmine.SpyObj<CommonDialogService>;
  let fixture: ComponentFixture<DocRegisterFormDialogComponent>;

  const options: DocRegisterOptions = {
    docTypes: [{ code: 'CTGD', name: 'Chứng thư giám định' }],
    contracts: [{ code: 'HD01', name: 'HD01', date: '2026-05-21' }],
    warehouses: [{ id: 4, code: 'K4', name: 'Kho Phong Châu', label: 'K4 - Kho Phong Châu' }],
    suppliers: [{ id: 9, code: 'NCC1', name: 'Công ty A' }],
    inspectionOrgs: [{ code: 'VNC', name: 'Vinacontrol' }],
    goodsCategories: [
      { id: 1, code: 'LT', name: 'Lương thực' },
      { id: 2, code: 'MUOI', name: 'Muối' },
    ],
    goods: [
      { id: 11, name: 'Gạo tẻ', parentId: 1 },
      { id: 12, name: 'Thóc tẻ', parentId: 1 },
      { id: 21, name: 'Muối ăn', parentId: 2 },
    ],
    bidPackages: [],
    currentOrgUnitId: 3,
    currentOrgUnitName: 'Chi cục KV I',
  };

  const record: DocRegisterRecord = {
    id: 7,
    contractNo: 'HD01',
    contractSignDate: '2026-05-21',
    docTypeCode: 'CTGD',
    docTypeName: 'Chứng thư giám định',
    docNo: 'CT-01',
    docDate: '2026-06-10',
    orgUnitName: 'Chi cục KV II',
    goodsCategoryId: 1,
    goodsCategoryName: 'Lương thực',
    goodsId: 11,
    goodsName: 'Gạo tẻ',
    inspectionOrg: 'Vinacontrol',
    status: 1,
    attachments: [{ documentId: 5, documentName: 'Bản scan', fileId: 50, fileName: 'a.pdf' }],
  };

  const saved: DocRegisterRecord = { id: 9, docNo: 'CT-01', status: 1 };

  const uploadedDoc = (documentId: number): DocRegisterUploadedDocument => ({
    documentId,
    documentName: `tep-${documentId}.pdf`,
    fileId: documentId * 10,
    fileName: `tep-${documentId}.pdf`,
    fileSize: 1,
  });

  /** Sự kiện `change` của input file với đúng một tệp được chọn. */
  const fileEvent = (file: File): Event => ({ target: { files: [file], value: 'C:\\fakepath\\tep' } }) as unknown as Event;

  function create(data: DocRegisterFormDialogData): DocRegisterFormDialogComponent {
    service = jasmine.createSpyObj<DocRegisterService>('DocRegisterService', [
      'create',
      'update',
      'uploadDocument',
      'deleteDocument',
    ]);
    service.create.and.returnValue(of(saved));
    service.update.and.returnValue(of(saved));
    service.uploadDocument.and.returnValue(of(uploadedDoc(5)));
    service.deleteDocument.and.returnValue(of(undefined));
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['confirmDiscardChanges']);
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    dialogService = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialogWithRef']);

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: DocRegisterService, useValue: service },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toastService },
        { provide: CommonDialogService, useValue: dialogService },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(DocRegisterFormDialogComponent, { set: { template: '', imports: [] } });
    fixture = TestBed.createComponent(DocRegisterFormDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  /** Điền đủ các ô bắt buộc (trừ bảng tệp). */
  function fillRequired(cmp: DocRegisterFormDialogComponent): void {
    cmp.form.patchValue({
      contractNo: 'HD01',
      docTypeCode: 'CTGD',
      docNo: ' CT-01 ',
      docDate: new Date(2026, 5, 10),
      goodsCategoryId: 1,
      inspectionOrg: 'Vinacontrol',
    });
    // Chọn Loại hàng xong ô Tên hàng hóa mới mở — và đã bị xóa giá trị cũ.
    cmp.form.controls.goodsId.setValue(11);
  }

  /** Thêm một dòng rồi chọn tệp cho dòng đó. */
  function attachFile(cmp: DocRegisterFormDialogComponent, fileName = 'scan.pdf'): void {
    cmp.handleAddAttachment();
    const row = cmp.attachments()[cmp.attachments().length - 1];
    cmp.handlePickFile(row);
    cmp.handleFilePicked(fileEvent(new File(['x'], fileName)));
  }

  describe('mở popup', () => {
    it('Thêm mới: form trống, Lưu tắt, Tên hàng hóa khóa, bảng tệp rỗng, Chi cục là chi cục đăng nhập', () => {
      const cmp = create({ mode: 'add', options });

      expect(cmp.canSave()).toBeFalse();
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
      expect(cmp.attachments()).toEqual([]);
      expect(cmp.orgUnitName).toBe('Chi cục KV I');
      expect(cmp.contractSignDateText()).toBe('');
    });

    it('Sửa: nạp đủ dữ liệu, Chi cục lấy theo bản ghi, Tên hàng hóa mở sẵn, và CHƯA sửa gì thì Lưu vẫn tắt', () => {
      const cmp = create({ mode: 'edit', record, options });

      expect(cmp.form.controls.docNo.value).toBe('CT-01');
      expect(cmp.orgUnitName).toBe('Chi cục KV II');
      expect(cmp.contractSignDateText()).toBe('21/05/2026');
      expect(cmp.form.controls.goodsId.enabled).toBeTrue();
      expect(cmp.form.controls.goodsId.value).toBe(11);
      expect(cmp.goodsOptions().map((option) => option.value)).toEqual([11, 12]);
      expect(cmp.attachments()).toHaveSize(1);
      expect(cmp.canSave()).toBeFalse();
    });

    it('bản ghi cũ trỏ giá trị danh mục không còn liệt kê: ô vẫn hiện đúng giá trị đã lưu', () => {
      const cmp = create({
        mode: 'edit',
        options,
        record: { ...record, docTypeCode: 'CU', docTypeName: 'Loại cũ đã ngừng dùng' },
      });

      expect(cmp.docTypeProps.options?.[0]).toEqual({ value: 'CU', label: 'Loại cũ đã ngừng dùng' });
      expect(cmp.form.controls.docTypeCode.value).toBe('CU');
    });

    it('Xem: form khóa, Lưu không làm gì, Đóng không hỏi xác nhận', () => {
      const cmp = create({ mode: 'view', record, options });

      expect(cmp.form.disabled).toBeTrue();
      expect(cmp.canSave()).toBeFalse();

      cmp.handleSubmit();
      expect(service.create).not.toHaveBeenCalled();
      expect(service.update).not.toHaveBeenCalled();

      cmp.handleCancel();
      expect(feedback.confirmDiscardChanges).not.toHaveBeenCalled();
      expect(dialogRef.close).toHaveBeenCalledWith(null);
    });
  });

  describe('Số hợp đồng và cascade Loại hàng → Tên hàng hóa', () => {
    it('chọn Số hợp đồng thì Ngày ký hợp đồng tự điền theo hợp đồng đó; bỏ chọn thì xóa', () => {
      const cmp = create({ mode: 'add', options });

      cmp.form.controls.contractNo.setValue('HD01');
      expect(cmp.contractSignDateText()).toBe('21/05/2026');

      cmp.form.controls.contractNo.setValue(null);
      expect(cmp.contractSignDateText()).toBe('');
    });

    it('chọn Loại hàng mở khóa Tên hàng hóa và chỉ liệt kê tên thuộc loại đó', () => {
      const cmp = create({ mode: 'add', options });

      cmp.form.controls.goodsCategoryId.setValue(1);

      expect(cmp.form.controls.goodsId.enabled).toBeTrue();
      expect(cmp.goodsOptions().map((option) => option.value)).toEqual([11, 12]);
    });

    it('đổi Loại hàng thì xóa Tên hàng đã chọn; bỏ chọn Loại hàng thì khóa lại', () => {
      const cmp = create({ mode: 'add', options });
      cmp.form.controls.goodsCategoryId.setValue(1);
      cmp.form.controls.goodsId.setValue(11);

      cmp.form.controls.goodsCategoryId.setValue(2);
      expect(cmp.form.controls.goodsId.value).toBeNull();
      expect(cmp.goodsOptions().map((option) => option.value)).toEqual([21]);

      cmp.form.controls.goodsCategoryId.setValue(null);
      expect(cmp.form.controls.goodsId.disabled).toBeTrue();
      expect(cmp.goodsOptions()).toEqual([]);
    });
  });

  describe('Số hợp đồng không có trong Quản lý hợp đồng → Ngày ký hợp đồng giữ giá trị đã lưu (Xem và Sửa)', () => {
    /** Chứng thư đã lưu với hợp đồng mà nguồn Quản lý hợp đồng (`options.contracts`) không còn liệt kê. */
    const orphanContractRecord: DocRegisterRecord = { ...record, contractNo: 'HD-CU', contractSignDate: '2025-01-02' };

    it('Xem: hiện đúng ngày ký đã lưu của hợp đồng không còn trong nguồn', () => {
      const cmp = create({ mode: 'view', record: orphanContractRecord, options });

      expect(cmp.contractSignDateText()).toBe('02/01/2025');
    });

    it('Sửa: mở lên vẫn giữ ngày ký đã lưu, chưa đụng gì thì Lưu vẫn tắt', () => {
      const cmp = create({ mode: 'edit', record: orphanContractRecord, options });

      expect(cmp.contractSignDateText()).toBe('02/01/2025');
      expect(cmp.canSave()).toBeFalse();
    });

    it('Sửa: chọn hợp đồng khác thì ngày đổi theo hợp đồng đó; chọn lại hợp đồng cũ thì ngày đã lưu quay lại, không bị xóa', () => {
      const cmp = create({ mode: 'edit', record: orphanContractRecord, options });

      cmp.form.controls.contractNo.setValue('HD01');
      expect(cmp.contractSignDateText()).toBe('21/05/2026');

      cmp.form.controls.contractNo.setValue('HD-CU');
      expect(cmp.contractSignDateText()).toBe('02/01/2025');
    });

    it('Sửa: hợp đồng còn trong nguồn thì ngày của nguồn thắng ngày đã lưu', () => {
      const cmp = create({
        mode: 'edit',
        record: { ...record, contractNo: 'HD01', contractSignDate: '1999-01-01' },
        options,
      });

      expect(cmp.contractSignDateText()).toBe('21/05/2026');
    });
  });

  describe('Bảng File tài liệu đính kèm: cột và nút Xem tài liệu (md dòng 115-118, 135)', () => {
    const headers = (cmp: DocRegisterFormDialogComponent) => cmp.attachmentColumns()[0].map((column) => column.header);
    const order = 'common.order';
    const name = 'qualityDocRegister.attachment.name';
    const file = 'qualityDocRegister.attachment.file';
    const action = 'common.action';

    it('Thêm mới: STT · Tên tài liệu · Tài liệu đính kèm · (cột hành động, tiêu đề trống) · Thao tác', () => {
      expect(headers(create({ mode: 'add', options }))).toEqual([order, name, file, '', action]);
    });

    it('Sửa: cùng thứ tự cột với Thêm mới', () => {
      expect(headers(create({ mode: 'edit', record, options }))).toEqual([order, name, file, '', action]);
    });

    it('Xem: bỏ cột hành động (đính kèm file + xóa dòng), chỉ còn STT · Tên tài liệu · Tài liệu đính kèm · Thao tác', () => {
      expect(headers(create({ mode: 'view', record, options }))).toEqual([order, name, file, action]);
    });

    it('nút 👁 mở popup Xem tài liệu với đúng tên tài liệu, tên tệp và id tệp của dòng — cả ở màn Xem', () => {
      const cmp = create({ mode: 'view', record, options });

      cmp.handlePreviewAttachment(cmp.attachments()[0]);

      expect(dialogService.openDialogWithRef).toHaveBeenCalledOnceWith(
        QualityFilePreviewDialogComponent,
        { documentName: 'Bản scan', fileName: 'a.pdf', fileId: 50 },
        jasmine.any(Object),
      );
    });

    it('dòng mới chỉ nhập tên, chưa chọn tệp: popup nhận id tệp rỗng để hiện thông tin dòng thay vì tải tệp', () => {
      const cmp = create({ mode: 'add', options });
      cmp.handleAddAttachment();
      cmp.handleAttachmentName(cmp.attachments()[0], 'Biên bản');

      cmp.handlePreviewAttachment(cmp.attachments()[0]);

      expect(dialogService.openDialogWithRef).toHaveBeenCalledOnceWith(
        QualityFilePreviewDialogComponent,
        { documentName: 'Biên bản', fileName: '', fileId: null },
        jasmine.any(Object),
      );
    });

    it('tệp vừa tải lên trong phiên (chưa lưu) cũng xem được: popup nhận id tệp vừa nhận từ máy chủ', () => {
      const cmp = create({ mode: 'add', options });
      attachFile(cmp);

      cmp.handlePreviewAttachment(cmp.attachments()[0]);

      expect(dialogService.openDialogWithRef).toHaveBeenCalledOnceWith(
        QualityFilePreviewDialogComponent,
        { documentName: '', fileName: 'tep-5.pdf', fileId: 50 },
        jasmine.any(Object),
      );
    });
  });

  describe('nút Lưu chỉ bật khi có thay đổi (md dòng 100)', () => {
    it('gõ vào một ô thì bật; gõ lại đúng giá trị ban đầu thì tắt lại', () => {
      const cmp = create({ mode: 'add', options });

      cmp.form.controls.docNo.setValue('CT-01');
      expect(cmp.canSave()).toBeTrue();

      cmp.form.controls.docNo.setValue('');
      expect(cmp.canSave()).toBeFalse();
    });

    it('thêm dòng trống vào bảng tệp chưa phải thay đổi', () => {
      const cmp = create({ mode: 'add', options });

      cmp.handleAddAttachment();

      expect(cmp.attachments()).toHaveSize(1);
      expect(cmp.canSave()).toBeFalse();
    });

    it('Đóng khi chưa sửa thì đóng ngay; đã sửa thì hỏi xác nhận rồi mới đóng', () => {
      const cmp = create({ mode: 'add', options });

      cmp.handleCancel();
      expect(dialogRef.close).toHaveBeenCalledWith(null);

      dialogRef.close.calls.reset();
      cmp.form.controls.docNo.setValue('CT-99');
      cmp.handleCancel();
      expect(feedback.confirmDiscardChanges).toHaveBeenCalledTimes(1);
      expect(dialogRef.close).not.toHaveBeenCalled();

      feedback.confirmDiscardChanges.calls.mostRecent().args[0]();
      expect(dialogRef.close).toHaveBeenCalledWith(null);
    });
  });

  describe('bảng "File tài liệu đính kèm"', () => {
    it('chọn tệp: upload ngay, dòng có documentId, đánh dấu mới upload và form đã thay đổi', () => {
      const cmp = create({ mode: 'add', options });

      attachFile(cmp);

      expect(service.uploadDocument).toHaveBeenCalledWith(jasmine.any(File), 'scan.pdf');
      expect(cmp.attachments()[0]).toEqual(
        jasmine.objectContaining({ documentId: 5, fileId: 50, fileName: 'tep-5.pdf', fresh: true, uploading: false }),
      );
      expect(cmp.canSave()).toBeTrue();
    });

    it('đã nhập Tên tài liệu thì dùng tên đó khi upload, không dùng tên tệp', () => {
      const cmp = create({ mode: 'add', options });
      cmp.handleAddAttachment();
      cmp.handleAttachmentName(cmp.attachments()[0], 'Bản scan chứng thư');

      cmp.handlePickFile(cmp.attachments()[0]);
      cmp.handleFilePicked(fileEvent(new File(['x'], 'scan.pdf')));

      expect(service.uploadDocument).toHaveBeenCalledWith(jasmine.any(File), 'Bản scan chứng thư');
    });

    it('sai định dạng hoặc quá dung lượng: báo lỗi và KHÔNG upload', () => {
      const cmp = create({ mode: 'add', options });
      const tooBig = new File(['x'], 'lon.pdf');
      Object.defineProperty(tooBig, 'size', { value: 21 * 1024 * 1024 });
      cmp.handleAddAttachment();
      const row = cmp.attachments()[0];

      cmp.handlePickFile(row);
      cmp.handleFilePicked(fileEvent(new File(['x'], 'virus.exe')));
      cmp.handlePickFile(row);
      cmp.handleFilePicked(fileEvent(tooBig));

      expect(toastService.error).toHaveBeenCalledTimes(2);
      expect(service.uploadDocument).not.toHaveBeenCalled();
      expect(cmp.attachments()[0].documentId).toBeNull();
    });

    it('upload lỗi thì dòng trở lại trạng thái chưa có tệp, chọn lại được', () => {
      const cmp = create({ mode: 'add', options });
      service.uploadDocument.and.returnValue(throwError(() => new Error('500')));

      attachFile(cmp);

      expect(cmp.attachments()[0]).toEqual(jasmine.objectContaining({ documentId: null, uploading: false }));
      expect(cmp.uploading()).toBeFalse();
    });

    it('tệp rỗng (0 byte): báo lỗi và KHÔNG upload — backend bỏ qua tệp rỗng nhưng vẫn tạo tài liệu không có tệp', () => {
      const cmp = create({ mode: 'add', options });
      cmp.handleAddAttachment();
      cmp.handlePickFile(cmp.attachments()[0]);

      cmp.handleFilePicked(fileEvent(new File([], 'rong.pdf')));

      expect(toastService.error).toHaveBeenCalledOnceWith('qualityDocRegister.attachment.emptyFile');
      expect(service.uploadDocument).not.toHaveBeenCalled();
      expect(cmp.attachments()[0].documentId).toBeNull();
    });

    it('backend trả 200 nhưng tệp không dùng được: dòng trở lại chưa có tệp và có báo lỗi; lỗi HTTP thường thì không báo thêm', () => {
      const cmp = create({ mode: 'add', options });
      service.uploadDocument.and.returnValue(throwError(() => new DocRegisterUploadError('không lưu được tệp')));

      attachFile(cmp);

      expect(toastService.error).toHaveBeenCalledOnceWith('qualityDocRegister.attachment.uploadFailed');
      expect(cmp.attachments()[0]).toEqual(jasmine.objectContaining({ documentId: null, uploading: false }));

      // Lỗi HTTP: interceptor đã báo, popup không báo thêm lần nữa.
      toastService.error.calls.reset();
      service.uploadDocument.and.returnValue(throwError(() => new Error('500')));
      cmp.handlePickFile(cmp.attachments()[0]);
      cmp.handleFilePicked(fileEvent(new File(['x'], 'scan.pdf')));

      expect(toastService.error).not.toHaveBeenCalled();
    });

    it('đang upload thì khóa nút Lưu', () => {
      const cmp = create({ mode: 'add', options });
      service.uploadDocument.and.returnValue(new Subject<DocRegisterUploadedDocument>());
      cmp.form.controls.docNo.setValue('CT-01');
      expect(cmp.canSave()).toBeTrue();

      attachFile(cmp);

      expect(cmp.uploading()).toBeTrue();
      expect(cmp.canSave()).toBeFalse();
    });

    it('xóa dòng VỪA UPLOAD thì xóa luôn tài liệu (dọn rác) và form trở lại như ban đầu', () => {
      const cmp = create({ mode: 'add', options });
      attachFile(cmp);

      cmp.handleRemoveAttachment(cmp.attachments()[0]);

      expect(service.deleteDocument).toHaveBeenCalledWith(5, true);
      expect(cmp.attachments()).toEqual([]);
      expect(cmp.canSave()).toBeFalse();
    });

    it('xóa dòng ĐÃ LƯU thì chưa xóa tài liệu — backend gỡ khi bấm Lưu; form đã thay đổi', () => {
      const cmp = create({ mode: 'edit', record, options });

      cmp.handleRemoveAttachment(cmp.attachments()[0]);

      expect(service.deleteDocument).not.toHaveBeenCalled();
      expect(cmp.canSave()).toBeTrue();
    });

    it('đổi tệp của dòng vừa upload thì xóa tài liệu cũ, giữ tài liệu mới', () => {
      const cmp = create({ mode: 'add', options });
      attachFile(cmp);
      service.uploadDocument.and.returnValue(of(uploadedDoc(6)));

      cmp.handlePickFile(cmp.attachments()[0]);
      cmp.handleFilePicked(fileEvent(new File(['x'], 'moi.pdf')));

      expect(service.deleteDocument).toHaveBeenCalledOnceWith(5, true);
      expect(cmp.attachments()[0].documentId).toBe(6);
    });

    it('đổi tệp của dòng ĐÃ LƯU thì không xóa tài liệu đã lưu (chỉ xóa khi bấm Lưu)', () => {
      const cmp = create({ mode: 'edit', record, options });
      service.uploadDocument.and.returnValue(of(uploadedDoc(6)));

      cmp.handlePickFile(cmp.attachments()[0]);
      cmp.handleFilePicked(fileEvent(new File(['x'], 'moi.pdf')));

      expect(service.deleteDocument).not.toHaveBeenCalled();
      expect(cmp.attachments()[0]).toEqual(jasmine.objectContaining({ documentId: 6, fresh: true }));
    });
  });

  describe('dọn tài liệu mồ côi khi đóng popup', () => {
    it('đóng popup mà CHƯA lưu thì xóa các tài liệu vừa upload', () => {
      const cmp = create({ mode: 'add', options });
      attachFile(cmp);

      fixture.destroy();

      expect(service.deleteDocument).toHaveBeenCalledOnceWith(5, true);
    });

    it('đóng popup sau khi ĐÃ LƯU thì giữ nguyên tài liệu (đã gắn vào chứng thư)', () => {
      const cmp = create({ mode: 'add', options });
      fillRequired(cmp);
      attachFile(cmp);
      cmp.handleSubmit();

      fixture.destroy();

      expect(dialogRef.close).toHaveBeenCalled();
      expect(service.deleteDocument).not.toHaveBeenCalled();
    });

    it('upload về muộn khi popup đã đóng thì xóa luôn tài liệu vừa tạo', () => {
      const cmp = create({ mode: 'add', options });
      const pending = new Subject<DocRegisterUploadedDocument>();
      service.uploadDocument.and.returnValue(pending);
      attachFile(cmp);

      fixture.destroy();
      expect(service.deleteDocument).not.toHaveBeenCalled();

      pending.next(uploadedDoc(5));
      expect(service.deleteDocument).toHaveBeenCalledOnceWith(5, true);
    });

    it('upload về muộn khi dòng đã bị xóa thì xóa luôn tài liệu vừa tạo', () => {
      const cmp = create({ mode: 'add', options });
      const pending = new Subject<DocRegisterUploadedDocument>();
      service.uploadDocument.and.returnValue(pending);
      attachFile(cmp);

      cmp.handleRemoveAttachment(cmp.attachments()[0]);
      pending.next(uploadedDoc(5));

      expect(service.deleteDocument).toHaveBeenCalledOnceWith(5, true);
    });
  });

  describe('Lưu', () => {
    it('chưa đủ dữ liệu: báo lỗi từng ô + lỗi inline bảng tệp, KHÔNG gọi API, popup không đóng', () => {
      const cmp = create({ mode: 'add', options });
      cmp.form.controls.docNo.setValue('CT-01');
      cmp.handleAddAttachment();
      expect(cmp.attachmentError()).toBeFalse();

      cmp.handleSubmit();

      expect(cmp.form.controls.contractNo.touched).toBeTrue();
      expect(cmp.form.controls.contractNo.hasError('required')).toBeTrue();
      expect(cmp.attachmentError()).toBeTrue();
      expect(service.create).not.toHaveBeenCalled();
      expect(dialogRef.close).not.toHaveBeenCalled();
    });

    it('đủ ô bắt buộc nhưng chưa có dòng tệp hợp lệ thì vẫn chặn, báo "Vui lòng nhập: File tài liệu đính kèm"', () => {
      const cmp = create({ mode: 'add', options });
      fillRequired(cmp);

      cmp.handleSubmit();

      expect(cmp.form.valid).toBeTrue();
      expect(cmp.attachmentError()).toBeTrue();
      expect(service.create).not.toHaveBeenCalled();

      attachFile(cmp);
      expect(cmp.attachmentError()).toBeFalse();
    });

    it('ô Số chứng thư chỉ có khoảng trắng coi như trống', () => {
      const cmp = create({ mode: 'add', options });
      fillRequired(cmp);
      cmp.form.controls.docNo.setValue('   ');

      expect(cmp.form.controls.docNo.hasError('required')).toBeTrue();
    });

    it('Thêm mới: gửi đúng body (cắt khoảng trắng, ngày yyyy-MM-dd) rồi đóng popup kèm kết quả', () => {
      const cmp = create({ mode: 'add', options });
      fillRequired(cmp);
      attachFile(cmp);

      cmp.handleSubmit();

      expect(service.create).toHaveBeenCalledWith(
        jasmine.objectContaining({
          contractNo: 'HD01',
          docTypeCode: 'CTGD',
          docNo: 'CT-01',
          docDate: '2026-06-10',
          goodsCategoryId: 1,
          goodsId: 11,
          inspectionOrg: 'Vinacontrol',
          attachments: [{ documentId: 5, documentName: null }],
        }),
      );
      expect(service.update).not.toHaveBeenCalled();
      expect(dialogRef.close).toHaveBeenCalledWith({ record: saved, savedMode: 'add' });
    });

    it('Sửa: gọi cập nhật kèm id và đúng danh sách tệp còn lại; không gọi thêm mới', () => {
      const cmp = create({ mode: 'edit', record, options });
      cmp.form.controls.note.setValue('Ký hiệu mẫu không khớp');

      cmp.handleSubmit();

      expect(service.update).toHaveBeenCalledWith(
        jasmine.objectContaining({
          id: 7,
          note: 'Ký hiệu mẫu không khớp',
          attachments: [{ documentId: 5, documentName: 'Bản scan' }],
        }),
      );
      expect(service.create).not.toHaveBeenCalled();
      expect(dialogRef.close).toHaveBeenCalledWith({ record: saved, savedMode: 'edit' });
    });

    it('không gửi các trường backend tự quyết (Chi cục, Ngày ký hợp đồng, Trạng thái)', () => {
      const cmp = create({ mode: 'edit', record, options });
      cmp.form.controls.note.setValue('x');

      cmp.handleSubmit();
      const body = service.update.calls.mostRecent().args[0] as unknown as Record<string, unknown>;

      expect('orgUnitName' in body).toBeFalse();
      expect('contractSignDate' in body).toBeFalse();
      expect('status' in body).toBeFalse();
    });

    it('backend từ chối (vd trùng số chứng thư) thì giữ popup, mở khóa nút Lưu để sửa rồi lưu lại', () => {
      const cmp = create({ mode: 'add', options });
      fillRequired(cmp);
      attachFile(cmp);
      service.create.and.returnValue(throwError(() => new Error('400')));

      cmp.handleSubmit();

      expect(dialogRef.close).not.toHaveBeenCalled();
      expect(cmp.submitting()).toBeFalse();
      expect(cmp.canSave()).toBeTrue();
    });
  });
});
