import { CommonModule } from '@angular/common';
import { Component, DestroyRef, inject, OnInit, signal, TemplateRef, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { RowActionsComponent } from '../../../../components/row-actions/row-actions.component';
import type { KeycloakUser } from '../../dto/users-management.dto';
import { UsersManagementFacade } from '../../users-management.facade';
import { USERS_PAGE_SIZE_OPTIONS } from '../../constants/users-management.const';
import { USERS_LIST_COLUMNS } from './users-management-list.const';

@Component({
  selector: 'dtnn-users-management-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmInputText,
    CmmSearchInputComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './users-management-list.component.html',
  styleUrl: './users-management-list.component.scss',
})
export class UsersManagementListComponent implements OnInit {
  readonly facade = inject(UsersManagementFacade);
  readonly pageSizeOptions = USERS_PAGE_SIZE_OPTIONS;
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('usernameColTemplate', { static: true }) usernameColTemplate!: TemplateRef<unknown>;
  @ViewChild('enableColTemplate', { static: true }) enableColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly advancedFilterVisible = signal(false);
  readonly quickForm = this.fb.group({ keyword: [''] });
  readonly filterForm = this.fb.group({ username: [''], email: [''] });
  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = USERS_LIST_COLUMNS(
      this.usernameColTemplate,
      this.enableColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  handleSearch(): void {
    this.facade.search({ ...this.quickForm.getRawValue(), ...this.filterForm.getRawValue() });
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({ username: '', email: '' });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: KeycloakUser): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: KeycloakUser): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: KeycloakUser): void {
    this.facade.confirmDelete(row);
  }
}
