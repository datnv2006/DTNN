import { ChangeDetectionStrategy, Component } from '@angular/core';
import { ManagementSidebarComponent } from '../management-sidebar/management-sidebar.component';
import { ManagementHeaderComponent } from '../management-header/management-header.component';

@Component({
  selector: 'cdtnn-main-layout',
  imports: [ManagementSidebarComponent, ManagementHeaderComponent],
  templateUrl: './main-layout.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MainLayoutComponent {}
