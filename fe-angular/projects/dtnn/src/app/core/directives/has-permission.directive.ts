import { Directive, effect, inject, Input, TemplateRef, ViewContainerRef } from '@angular/core';
import { PermissionService } from '../services/permission.service';

/**
 * Ẩn/hiện phần tử theo quyền chức năng (Rule/frontend-angular.md §11.8).
 *
 * <p>Chốt: **không có quyền → ẩn nút**. Có quyền nhưng nghiệp vụ chưa cho thì KHÔNG dùng
 * directive này — để nút hiện và `disabled` kèm tooltip nêu lý do.</p>
 *
 * <p>Directive DUY NHẤT cho việc này; cấm mỗi màn tự viết `*ngIf` kiểm quyền.</p>
 *
 * ```html
 * <cmm-button *cdtnnHasPermission="'REPORT_MANAGEMENT'" ... />
 * ```
 */
@Directive({
  selector: '[cdtnnHasPermission]',
  standalone: true,
})
export class HasPermissionDirective {
  private readonly templateRef = inject(TemplateRef<unknown>);
  private readonly viewContainer = inject(ViewContainerRef);
  private readonly permissionService = inject(PermissionService);

  private code = '';
  private rendered = false;

  constructor() {
    // Quyền nạp bất đồng bộ; effect chạy lại khi PermissionService cập nhật signal.
    effect(() => {
      this.permissionService.isLoaded();
      this.render();
    });
  }

  @Input({ required: true })
  set cdtnnHasPermission(code: string) {
    this.code = code;
    this.render();
  }

  private render(): void {
    const allowed = this.permissionService.hasPermission(this.code);
    if (allowed && !this.rendered) {
      this.viewContainer.createEmbeddedView(this.templateRef);
      this.rendered = true;
      return;
    }
    if (!allowed && this.rendered) {
      this.viewContainer.clear();
      this.rendered = false;
    }
  }
}
