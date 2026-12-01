import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { CmmTextDirective, StatusBadgeDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { MyWorkItem } from '../../dto/my-work.dto';
import { myWorkBadges, myWorkLink, relativeTime } from '../../utils/my-work.util';

/**
 * Một thẻ việc (prototype `.vct-task`): icon · tên chứng từ/báo cáo + dòng phụ · badge trạng thái.
 * Bấm / Enter / Space ⇒ phát `open`; trang quyết định điều hướng. Thẻ không có đích (báo cáo mất mã cấu hình)
 * thì không bấm được.
 */
@Component({
  selector: 'dtnn-my-work-task-item',
  standalone: true,
  imports: [CmmTextDirective, StatusBadgeDirective, TranslatePipe],
  templateUrl: './my-work-task-item.component.html',
  styleUrl: './my-work-task-item.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MyWorkTaskItemComponent {
  readonly item = input.required<MyWorkItem>();
  /** `true` = nhóm Đang chờ duyệt (dòng phụ có tên bước, badge chờ/hạn); `false` = Đã thực hiện. */
  readonly pending = input<boolean>(true);
  readonly open = output<MyWorkItem>();

  readonly canOpen = computed(() => myWorkLink(this.item()) !== null);
  readonly title = computed(() => [this.item().typeName, this.item().code].filter(Boolean).join(' '));
  /** Dòng phụ: bước (chờ duyệt) · đơn vị · người lập — bỏ phần trống, nối bằng CSS. */
  readonly meta = computed(() => {
    const i = this.item();
    return [this.pending() ? i.stepName : null, i.orgName, i.creatorName].filter((v): v is string => !!v);
  });
  readonly ago = computed(() => relativeTime(this.item().actionAt));
  readonly badges = computed(() => myWorkBadges(this.item(), this.pending()));
  readonly icon = computed(() =>
    this.item().ownerTable === 'REPORT_INSTANCE' ? 'pi pi-chart-bar' : 'pi pi-file-edit',
  );

  handleOpen(): void {
    if (this.canOpen()) {
      this.open.emit(this.item());
    }
  }

  handleKey(event: KeyboardEvent): void {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      this.handleOpen();
    }
  }
}
