import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, Subject, of, throwError } from 'rxjs';
import { QualityFileDownloadService } from '../../services/quality-file-download.service';
import { type QualityFilePreviewData, QualityFilePreviewDialogComponent } from './file-preview-dialog.component';

describe('QualityFilePreviewDialogComponent — popup "Xem tài liệu" (logic, bỏ template)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let files: jasmine.SpyObj<QualityFileDownloadService>;

  /** Nội dung tệp `size` byte — backend trả `application/octet-stream` nên blob gốc không mang MIME. */
  const content = (size = 2048): Blob => new Blob([new Uint8Array(size)], { type: 'application/octet-stream' });

  function create(data: QualityFilePreviewData, blob$: Observable<Blob> = of(content())) {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    files = jasmine.createSpyObj<QualityFileDownloadService>('QualityFileDownloadService', ['getBlob']);
    files.getBlob.and.returnValue(blob$);
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: QualityFileDownloadService, useValue: files },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(QualityFilePreviewDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(QualityFilePreviewDialogComponent);
    fixture.detectChanges();
    return { fixture, cmp: fixture.componentInstance };
  }

  describe('3 ca của popup theo dòng', () => {
    it('dòng trống (chưa tên, chưa tệp): báo chưa có tài liệu để xem, không tải tệp, tiêu đề dùng tên mặc định', () => {
      const { cmp } = create({ documentName: '   ', fileName: '', fileId: null });

      expect(cmp.state()).toBe('empty');
      expect(files.getBlob).not.toHaveBeenCalled();
      expect(cmp.title).toBe('qualityFilePreview.defaultName');
      expect(cmp.canDownload()).toBeFalse();
    });

    it('dòng có tên nhưng chưa có tệp: hiện thông tin dòng, không tải tệp, tiêu đề là tên tài liệu', () => {
      const { cmp } = create({ documentName: ' Biên bản giám định ', fileName: '', fileId: null });

      expect(cmp.state()).toBe('info');
      expect(files.getBlob).not.toHaveBeenCalled();
      expect(cmp.title).toBe('Biên bản giám định');
      expect(cmp.documentName).toBe('Biên bản giám định');
      expect(cmp.canDownload()).toBeFalse();
    });

    it('dòng có tệp thật: tải nội dung theo id tệp; tiêu đề ưu tiên tên tệp hơn tên tài liệu', () => {
      const { cmp } = create({ documentName: 'Bản scan', fileName: 'ct-01.pdf', fileId: 50 });

      expect(files.getBlob).toHaveBeenCalledOnceWith(50);
      expect(cmp.title).toBe('ct-01.pdf');
    });
  });

  describe('dòng có tệp thật', () => {
    let objectUrl: jasmine.Spy<(obj: Blob | MediaSource) => string>;

    beforeEach(() => {
      objectUrl = spyOn(URL, 'createObjectURL').and.returnValue('blob:tep-1');
    });

    it('PDF: xem trong khung PDF với MIME gán lại theo đuôi, có nút Tải xuống', () => {
      const { cmp } = create({ fileName: 'ct-01.PDF', fileId: 50 });

      expect(cmp.state()).toBe('pdf');
      expect(cmp.pdfUrl()).not.toBeNull();
      expect(cmp.imageUrl()).toBeNull();
      expect(cmp.canDownload()).toBeTrue();
      const shown = objectUrl.calls.mostRecent().args[0] as Blob;
      expect(shown.type).toBe('application/pdf');
      expect(shown.size).toBe(2048);
    });

    it('ảnh: xem bằng thẻ ảnh với MIME theo đuôi, có nút Tải xuống', () => {
      const { cmp } = create({ fileName: 'anh-quet.PNG', fileId: 51 });

      expect(cmp.state()).toBe('image');
      expect(cmp.imageUrl()).toBe('blob:tep-1');
      expect(cmp.pdfUrl()).toBeNull();
      expect(cmp.canDownload()).toBeTrue();
      expect((objectUrl.calls.mostRecent().args[0] as Blob).type).toBe('image/png');
    });

    it('định dạng khác (Word/Excel): chỉ thông tin tệp kèm dung lượng + Tải xuống, không khung xem', () => {
      const { cmp } = create({ fileName: 'bien-ban.docx', fileId: 52 });

      expect(cmp.state()).toBe('other');
      expect(cmp.extension).toBe('docx');
      expect(cmp.sizeKb()).toBe(2);
      expect(cmp.pdfUrl()).toBeNull();
      expect(cmp.imageUrl()).toBeNull();
      expect(cmp.canDownload()).toBeTrue();
    });

    it('dung lượng nhỏ hơn 1 KB vẫn hiện tối thiểu 1 KB', () => {
      const { cmp } = create({ fileName: 'nho.xlsx', fileId: 53 }, of(content(100)));

      expect(cmp.sizeKb()).toBe(1);
    });

    it('đang tải: chưa có nội dung nên chưa Tải xuống được; có nội dung rồi thì chuyển sang xem', () => {
      const pending = new Subject<Blob>();
      const { cmp } = create({ fileName: 'ct-01.pdf', fileId: 50 }, pending);

      expect(cmp.state()).toBe('loading');
      expect(cmp.canDownload()).toBeFalse();

      pending.next(content());
      expect(cmp.state()).toBe('pdf');
      expect(cmp.canDownload()).toBeTrue();
    });

    it('tải lỗi: báo không tải được, không có nút Tải xuống', () => {
      const { cmp } = create({ fileName: 'ct-01.pdf', fileId: 50 }, throwError(() => new Error('mạng đứt')));

      expect(cmp.state()).toBe('failed');
      expect(cmp.canDownload()).toBeFalse();
    });

    it('Tải xuống: dùng nội dung đã tải, lưu đúng tên tệp, không gọi máy chủ lần nữa', () => {
      const clicked: HTMLAnchorElement[] = [];
      spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
        clicked.push(this);
      });
      const { cmp } = create({ fileName: 'ct-01.pdf', fileId: 50 });

      cmp.download();

      expect(clicked).toHaveSize(1);
      expect(clicked[0].download).toBe('ct-01.pdf');
      expect(clicked[0].href).toBe('blob:tep-1');
      expect(files.getBlob).toHaveBeenCalledTimes(1);
    });

    it('Tải xuống khi chưa có nội dung thì không làm gì', () => {
      const click = spyOn(HTMLAnchorElement.prototype, 'click');
      const { cmp } = create({ fileName: 'ct-01.pdf', fileId: 50 }, new Subject<Blob>());

      cmp.download();

      expect(click).not.toHaveBeenCalled();
    });

    it('đóng popup thì thu hồi URL đã tạo', () => {
      const revoke = spyOn(URL, 'revokeObjectURL');
      const { fixture } = create({ fileName: 'anh.png', fileId: 51 });

      fixture.destroy();

      expect(revoke).toHaveBeenCalledOnceWith('blob:tep-1');
    });

    it('đóng popup khi nội dung chưa về thì bỏ luôn việc tải — nội dung về muộn không tạo URL mồ côi', () => {
      const pending = new Subject<Blob>();
      const { fixture } = create({ fileName: 'anh.png', fileId: 51 }, pending);

      fixture.destroy();
      pending.next(content());

      expect(objectUrl).not.toHaveBeenCalled();
    });
  });

  it('nút Đóng / dấu × đóng popup', () => {
    const { cmp } = create({ documentName: 'Biên bản' });

    cmp.handleCancel();

    expect(dialogRef.close).toHaveBeenCalledTimes(1);
  });
});
