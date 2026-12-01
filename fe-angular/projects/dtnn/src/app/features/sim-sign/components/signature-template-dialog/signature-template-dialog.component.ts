import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  type OnDestroy,
  type OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { map, take } from 'rxjs';
import type { SignatureTemplate } from '../../dto/sim-sign.dto';
import { SimSignApiService } from '../../services/sim-sign-api.service';
import { ObjectUrlStore } from '../../utils/object-url-store';
import { simErrorMessage } from '../../utils/sim-sign-error.util';
import { SignatureTemplateFormComponent } from './signature-template-form.component';

export interface SignatureTemplateDialogData {
  /** Mẫu đang chọn ở màn ký (để đánh dấu dòng). */
  currentId: string | null;
}

/** Kết quả đóng hộp: mẫu được chọn (nếu có) + những mẫu đã sửa / xoá để màn ký cập nhật mẫu đang chọn. */
export interface SignatureTemplateDialogResult {
  chosen: SignatureTemplate | null;
  updated: SignatureTemplate[];
  deletedIds: string[];
}

export const TEMPLATE_PAGE_SIZE = 5;

/** Hộp "Chọn chữ ký số" (ĐT §9.3): bảng mẫu 5 dòng/trang + thêm / sửa / xoá / đặt mặc định. Bấm dòng = chọn. */
@Component({
  selector: 'dtnn-signature-template-dialog',
  standalone: true,
  imports: [
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmTextDirective,
    ActionIconButtonComponent,
    SignatureTemplateFormComponent,
  ],
  templateUrl: './signature-template-dialog.component.html',
  styleUrl: './signature-template-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignatureTemplateDialogComponent implements OnInit, OnDestroy {
  private readonly api = inject(SimSignApiService);
  private readonly ref = inject(DynamicDialogRef);
  private readonly dialogs = inject(CommonDialogService);
  private readonly toast = inject(ToastService);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as SignatureTemplateDialogData;
  private readonly urls = new ObjectUrlStore();
  private readonly destroyRef = inject(DestroyRef);
  private readonly updated = new Map<string, SignatureTemplate>();
  private readonly deletedIds = new Set<string>();

  readonly currentId = this.data.currentId ?? null;
  readonly mode = signal<'list' | 'form'>('list');
  readonly rows = signal<SignatureTemplate[]>([]);
  readonly images = signal<Record<string, string>>({});
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly editing = signal<SignatureTemplate | null>(null);

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.templates(page, TEMPLATE_PAGE_SIZE).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (res) => {
        this.loading.set(false);
        if (res.content.length === 0 && page > 0) {
          this.load(page - 1);
          return;
        }
        this.dropImagesNotIn(res.content);
        this.rows.set(res.content);
        this.page.set(res.number);
        this.totalPages.set(res.totalPages);
        for (const row of res.content) {
          this.loadImage(row);
        }
      },
      error: (e) => {
        this.loading.set(false);
        this.error.set(simErrorMessage(e));
      },
    });
  }

  /** Ảnh mẫu tải bằng HttpClient (có token) rồi `blob:` URL — không đặt URL API vào `<img src>`. */
  private loadImage(row: SignatureTemplate): void {
    this.api
      .templateImage(row.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (blob) => {
          // Đã lật sang trang khác trước khi ảnh về ⇒ dòng không còn hiện, không giữ blob URL cho nó.
          if (!this.rows().some((r) => r.id === row.id)) {
            return;
          }
          this.urls.revoke(this.images()[row.id]);
          this.images.update((m) => ({ ...m, [row.id]: this.urls.add(blob) }));
        },
        error: () => undefined, // thiếu ảnh xem trước không chặn việc chọn mẫu
      });
  }

  /** Lật trang / tải lại: thu hồi blob URL của các dòng không còn hiện (không để dồn lại tới lúc đóng hộp). */
  private dropImagesNotIn(shown: SignatureTemplate[]): void {
    const keep = new Set(shown.map((r) => r.id));
    this.images.update((current) => {
      const next: Record<string, string> = {};
      for (const [id, url] of Object.entries(current)) {
        if (keep.has(id)) {
          next[id] = url;
        } else {
          this.urls.revoke(url);
        }
      }
      return next;
    });
  }

  imageOf(row: SignatureTemplate | null): string | null {
    return row ? (this.images()[row.id] ?? null) : null;
  }

  choose(row: SignatureTemplate): void {
    this.close(row);
  }

  setDefault(row: SignatureTemplate): void {
    this.api.setDefaultTemplate(row.id).subscribe({
      next: () => this.load(0),
      error: (e) => this.error.set(simErrorMessage(e)),
    });
  }

  add(): void {
    this.editing.set(null);
    this.mode.set('form');
  }

  edit(row: SignatureTemplate): void {
    this.editing.set(row);
    this.mode.set('form');
  }

  onSaved(saved: SignatureTemplate): void {
    this.updated.set(saved.id, saved);
    this.mode.set('list');
    this.load(this.editing() ? this.page() : 0);
  }

  remove(row: SignatureTemplate): void {
    this.dialogs
      .openDialog(DialogConfirmComponent, {
        title: 'Xóa mẫu chữ ký',
        description: `Bạn có chắc chắn muốn xóa mẫu "${row.name}"?`,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'Xóa',
        submitHandler: (r: DynamicDialogRef) => r.close(true),
        closeHandler: (r: DynamicDialogRef) => r.close(false),
      })
      .pipe(
        take(1),
        map((v) => v === true),
      )
      .subscribe((ok) => {
        if (ok) {
          this.api.deleteTemplate(row.id).subscribe({
            next: () => {
              this.deletedIds.add(row.id);
              this.toast.success('Đã xóa mẫu chữ ký.');
              this.load(this.page());
            },
            error: (e) => this.error.set(simErrorMessage(e)),
          });
        }
      });
  }

  /** Hàm mà `CommonDialogService` gọi khi bấm ra ngoài: đang ở form thì về danh sách, không thì đóng hộp. */
  handleCancel(): void {
    if (this.mode() === 'form') {
      this.mode.set('list');
      return;
    }
    this.close(null);
  }

  /** Nút × ở đầu hộp: đóng hẳn, không chọn mẫu nào. */
  handleClose(): void {
    this.close(null);
  }

  private close(chosen: SignatureTemplate | null): void {
    const result: SignatureTemplateDialogResult = {
      chosen,
      updated: [...this.updated.values()],
      deletedIds: [...this.deletedIds],
    };
    this.ref.close(result);
  }

  ngOnDestroy(): void {
    this.urls.revokeAll();
  }
}
