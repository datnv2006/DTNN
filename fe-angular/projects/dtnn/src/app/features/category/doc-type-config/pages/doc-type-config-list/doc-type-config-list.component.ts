import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, TemplateRef, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { DOC_TYPE_PAGE_SIZE_OPTIONS, STOCK_EFFECT_OPTIONS } from '../../../doc-type/constants/doc-type.const';
import { DocType } from '../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigFacade } from '../../doc-type-config.facade';
import { DOC_TYPE_LIST_COLUMNS } from './doc-type-config-list.const';

@Component({
  selector: 'cdtnn-doc-type-config-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
  ],
  templateUrl: './doc-type-config-list.component.html',
  styleUrl: './doc-type-config-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [DocTypeConfigFacade],
})
export class DocTypeConfigListComponent implements OnInit {
  readonly facade = inject(DocTypeConfigFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('nameColTemplate', { static: true }) nameColTemplate!: TemplateRef<unknown>;
  @ViewChild('numberingColTemplate', { static: true }) numberingColTemplate!: TemplateRef<unknown>;
  @ViewChild('behaviourColTemplate', { static: true }) behaviourColTemplate!: TemplateRef<unknown>;
  @ViewChild('configColTemplate', { static: true }) configColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = DOC_TYPE_PAGE_SIZE_OPTIONS;
  readonly stockEffectOptions = [
    { value: null, label: this.translate.instant('common.all') },
    ...STOCK_EFFECT_OPTIONS.map((option) => ({
      value: option.value,
      label: this.translate.instant(option.label),
    })),
  ];

  readonly filterForm = this.fb.group({
    stockEffect: [null as string | null],
    status: [null as number | null],
  });

  quickSearchValue = '';
  columns: ColumnDefinition[][] = [];
  private quickSearchTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => {
      if (this.quickSearchTimer) {
        clearTimeout(this.quickSearchTimer);
      }
      this.facade.destroy();
    });
  }

  ngOnInit(): void {
    this.columns = DOC_TYPE_LIST_COLUMNS(
      this.codeColTemplate,
      this.nameColTemplate,
      this.numberingColTemplate,
      this.behaviourColTemplate,
      this.configColTemplate,
      this.statusColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
    this.filterForm.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.handleSearch());
  }

  handleQuickSearch(event: Event): void {
    this.quickSearchValue = (event.target as HTMLInputElement).value;
    if (this.quickSearchTimer) {
      clearTimeout(this.quickSearchTimer);
    }
    this.quickSearchTimer = setTimeout(() => this.handleSearch(), 300);
  }

  handleSearch(): void {
    const raw = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickSearchValue.trim() || null,
      stockEffect: raw.stockEffect,
      status: raw.status,
    });
  }

  handleReset(): void {
    this.filterForm.reset({ stockEffect: null, status: null }, { emitEvent: false });
    this.quickSearchValue = '';
    if (this.quickSearchTimer) {
      clearTimeout(this.quickSearchTimer);
      this.quickSearchTimer = null;
    }
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleView(row: DocType): void {
    this.facade.openDetailDialog(row);
  }

  handleEdit(row: DocType): void {
    if (row.status === 1) {
      this.facade.openFormDialog('edit', row);
    }
  }

  handleDelete(row: DocType): void {
    if (row.status === 1) {
      this.facade.confirmDelete(row);
    }
  }

  handleCopy(row: DocType): void {
    if (row.status === 1) {
      this.facade.openCopyDialog(row);
    }
  }

  stockEffectLabel(value?: string | null): string {
    const option = STOCK_EFFECT_OPTIONS.find((item) => item.value === value);
    return option ? this.translate.instant(option.label) : (value ?? '');
  }

  /** Hiển thị được cả dữ liệu mới dạng `{MaChungTu}/{So}/{Nam}` và JSON cũ. */
  numberingRuleLabel(value?: string | null): string {
    const raw = value?.trim();
    if (!raw) {
      return '—';
    }
    if (!raw.startsWith('[')) {
      return raw;
    }
    try {
      const tokens = JSON.parse(raw);
      if (Array.isArray(tokens)) {
        return tokens
          .map((token) => String(token).trim())
          .filter(Boolean)
          .map((token) => (token.startsWith('{') ? token : `{${token}}`))
          .join('/');
      }
    } catch {
      // Dữ liệu không phải JSON hợp lệ: giữ nguyên để người dùng vẫn nhận diện được.
    }
    return raw;
  }
}
