import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { CdtnnSidebarComponent, type ICdtnnMenuItem } from '@cdtnn-core/ui';

@Component({
  selector: 'cdtnn-management-sidebar',
  imports: [CommonModule, CdtnnSidebarComponent],
  templateUrl: './management-sidebar.component.html',
  styleUrl: './management-sidebar.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  standalone: true,
})
export class ManagementSidebarComponent {
  private readonly router = inject(Router);

  isCollapsed = signal<boolean>(false);
  activeMenuId = signal<string>('dashboard');

  sidebarItems = signal<ICdtnnMenuItem[]>([
    {
      id: 'dashboard',
      label: 'Tổng quan hệ thống',
      icon: 'pi pi-chart-bar',
      route: '/dashboard',
    },
    {
      id: 'qldd',
      label: 'Quản lý định danh',
      icon: 'pi pi-id-card',
      expanded: true,
      children: [
        {
          id: 'qldd-internal',
          label: 'Người dùng nội bộ Cục DTNN',
          route: '/dashboard',
        },
        {
          id: 'qldd-market',
          label: 'Người dùng đơn vị thị trường',
        },
        {
          id: 'qldd-external',
          label: 'Tổ chức / Cá nhân bên ngoài',
        },
        {
          id: 'qldd-requests',
          label: 'Yêu cầu tạo tài khoản',
          badge: '3 mới',
          badgeSeverity: 'danger',
        },
      ],
    },
    {
      id: 'qlpq',
      label: 'Quản lý phân quyền',
      icon: 'pi pi-shield',
      expanded: false,
      children: [
        {
          id: 'qlpq-group',
          label: 'Quản lý nhóm người dùng',
        },
        {
          id: 'qlpq-role',
          label: 'Quản lý vai trò người dùng',
        },
        {
          id: 'qlpq-approval',
          label: 'Phê duyệt quyền truy cập',
        },
      ],
    },
    {
      id: 'sso',
      label: 'Xác thực & Đăng nhập SSO',
      icon: 'pi pi-lock',
    },
    {
      id: 'audit',
      label: 'Kiểm soát & Tuân thủ',
      icon: 'pi pi-check-circle',
      expanded: false,
      children: [
        {
          id: 'audit-log',
          label: 'Nhật ký truy cập bất thường',
          badge: 'Cảnh báo',
          badgeSeverity: 'warn',
        },
        {
          id: 'audit-report',
          label: 'Báo cáo thống kê người dùng',
        },
        {
          id: 'audit-backup',
          label: 'Sao lưu & Phục hồi cấu hình',
        },
      ],
    },
  ]);

  handleItemSelect(item: ICdtnnMenuItem): void {
    this.activeMenuId.set(item.id);
    if (item.route) {
      this.router.navigate([item.route]);
    }
  }
}
