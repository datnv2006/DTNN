import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { DocType } from '../../../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../../../doc-type/services/doc-type.service';

export interface CopyDocTypeConfigDialogData {
  /** Chứng từ gốc — nguồn của cấu hình được chép. */
  source: DocType;
}

/**
 * Popup "Nhân bản cấu hình: {tên gốc}" (cau-hinh-chung-tu.md §3.3).
 *
 * Chỉ SAO CHÉP phần cấu hình sang một chứng từ ĐÃ CÓ — không tạo `DOC_TYPE` mới, không đổi thông tin
 * chung của đích, không ghi đè. Danh sách đích do backend lọc (Hiệu lực · chưa có cấu hình · khác
 * chứng từ gốc) bằng đúng điều kiện mà API nhân bản kiểm lại khi ghi.
 *
 * Đóng bằng `DocType` của chứng từ đích khi nhân bản xong; Hủy/đóng → `null`.
 */
@Component({
  selector: 'cdtnn-copy-doc-type-config-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective, CmmTextDirective, ConfigSelectComponent],
  templateUrl: './copy-doc-type-config-dialog.component.html',
  styleUrl: './copy-doc-type-config-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CopyDocTypeConfigDialogComponent implements OnInit {
  private readonly service = inject(DocTypeService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogData = inject(DynamicDialogConfig).data as CopyDocTypeConfigDialogData;

  readonly source = this.dialogData.source;

  readonly loading = signal(true);
  readonly submitting = signal(false);
  readonly submitAttempted = signal(false);
  readonly targetCode = signal('');
  private readonly targets = signal<DocType[]>([]);

  /** `Mã — Tên`, đúng định dạng ô chọn của tài liệu. */
  readonly targetOptions = computed(() =>
    this.targets().map((target) => ({ value: target.code, label: `${target.code} — ${target.name}` })),
  );

  readonly isEmpty = computed(() => !this.loading() && this.targets().length === 0);
  readonly showRequiredError = computed(() => this.submitAttempted() && !this.targetCode());

  ngOnInit(): void {
    this.service.getCopyTargets(this.source.code).subscribe({
      next: (targets: DocType[]) => {
        this.targets.set(targets ?? []);
        this.loading.set(false);
      },
      // AppInterceptor hiện lỗi backend; ô chọn rỗng thì nút Nhân bản vẫn chặn ở bước chọn đích.
      error: () => this.loading.set(false),
    });
  }

  onTargetChange(code: string | null | undefined): void {
    this.targetCode.set(code ?? '');
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  handleSubmit(): void {
    if (this.submitting()) {
      return;
    }
    this.submitAttempted.set(true);
    const target = this.targetCode();
    if (!target) {
      return;
    }

    this.submitting.set(true);
    this.service.copyConfig(this.source.code, target).subscribe({
      next: (copied: DocType) => {
        this.submitting.set(false);
        this.dialogRef.close(copied);
      },
      // Đích vừa bị người khác cấu hình (backend kiểm lại) hoặc lỗi khác: AppInterceptor hiện thông báo,
      // popup giữ nguyên để chọn đích khác.
      error: () => this.submitting.set(false),
    });
  }
}
