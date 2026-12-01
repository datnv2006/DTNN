import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { CdtnnHeaderComponent, type ICdtnnUser } from '@cdtnn-core/ui';

@Component({
  selector: 'cdtnn-management-header',
  imports: [CdtnnHeaderComponent],
  templateUrl: './management-header.component.html',
  styleUrl: './management-header.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  standalone: true,
})
export class ManagementHeaderComponent {
  readonly user = signal<ICdtnnUser>({
    name: 'Cán bộ Quản trị',
    role: 'Quản trị viên hệ thống',
    department: 'Cục Dự trữ Nhà nước',
  });

  handleSearch(_query: string): void {
    // Search handler
  }

  handleNotification(): void {
    // Notification handler
  }

  handleProfile(): void {
    // Profile handler
  }
}

