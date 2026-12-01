import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  type OnInit,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  DATA_TYPE_OPTIONS,
  DOC_FIELD_KEY_ACTIVE,
  DOC_FIELD_KEY_PAGE_SIZE_OPTIONS,
  SOURCE_KIND_OPTIONS,
  STORAGE_OPTIONS,
  CLICK_ACTION_OPTIONS,
} from '../../constants/doc-field-key.const';
import { DocFieldKeyFacade } from '../../doc-field-key.facade';
import type { DocFieldKeyDto } from '../../dto/doc-field-key.dto';
import { DOC_FIELD_KEY_LIST_COLUMNS } from './doc-field-key-list.const';

@Component({
  selector: 'cdtnn-doc-field-key-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './doc-field-key-list.component.html',
  styleUrl: './doc-field-key-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [DocFieldKeyFacade],
})
export class DocFieldKeyListComponent implements OnInit {
  readonly facade = inject(DocFieldKeyFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('fieldKeyColTemplate', { static: true }) fieldKeyColTemplate!: TemplateRef<unknown>;
  @ViewChild('labelColTemplate', { static: true }) labelColTemplate!: TemplateRef<unknown>;
  @ViewChild('dataTypeColTemplate', { static: true }) dataTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('storageColTemplate', { static: true }) storageColTemplate!: TemplateRef<unknown>;
  @ViewChild('sourceColTemplate', { static: true }) sourceColTemplate!: TemplateRef<unknown>;
  @ViewChild('showInListColTemplate', { static: true }) showInListColTemplate!: TemplateRef<unknown>;
  @ViewChild('clickColTemplate', { static: true }) clickColTemplate!: TemplateRef<unknown>;
  @ViewChild('usedByColTemplate', { static: true }) usedByColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = DOC_FIELD_KEY_PAGE_SIZE_OPTIONS;
  readonly activeValue = DOC_FIELD_KEY_ACTIVE;

  readonly dataTypeOptions = DATA_TYPE_OPTIONS.map((opt) => ({
    value: opt.value,
    label: this.translate.instant(opt.label),
  }));

  readonly statusOptions = [
    { label: this.translate.instant('docFieldKey.status.active'), value: DOC_FIELD_KEY_ACTIVE },
    { label: this.translate.instant('docFieldKey.status.inactive'), value: 0 },
  ];

  /** Ô tìm nhanh — tách khỏi lọc nâng cao, khớp khuôn `ap-domain-list`/`goods-category-list`. */
  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    dataType: [null as string | null],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = DOC_FIELD_KEY_LIST_COLUMNS({
      fieldKeyTemplate: this.fieldKeyColTemplate,
      labelTemplate: this.labelColTemplate,
      dataTypeTemplate: this.dataTypeColTemplate,
      storageTemplate: this.storageColTemplate,
      sourceTemplate: this.sourceColTemplate,
      showInListTemplate: this.showInListColTemplate,
      clickTemplate: this.clickColTemplate,
      usedByTemplate: this.usedByColTemplate,
      statusTemplate: this.statusColTemplate,
      actionTemplate: this.actionColTemplate,
    });
    this.facade.init();
    this.quickForm.controls.keyword.valueChanges.pipe(debounceTime(300), distinctUntilChanged(),
      takeUntilDestroyed(this.destroyRef)).subscribe(() => this.handleSearch());
    this.filterForm.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.handleSearch());
  }

  dataTypeLabel(code: string): string {
    const opt = DATA_TYPE_OPTIONS.find((o) => o.value === code);
    return opt ? this.translate.instant(opt.label) : code;
  }

  storageLabel(code: string): string {
    const opt = STORAGE_OPTIONS.find((o) => o.value === code);
    return opt ? this.translate.instant(opt.label) : code;
  }

  sourceKindLabel(code?: string | null): string {
    if (!code) {
      return '';
    }
    const opt = SOURCE_KIND_OPTIONS.find((o) => o.value === code);
    return opt ? this.translate.instant(opt.label) : code;
  }

  clickLabel(code?: string | null): string {
    const option = CLICK_ACTION_OPTIONS.find((o) => o.value === code);
    return option ? this.translate.instant(option.label) : '—';
  }

  handleSearch(): void {
    const quick = this.quickForm.getRawValue();
    const raw = this.filterForm.getRawValue();
    this.facade.search({
      keyword: quick.keyword?.trim() || null,
      dataType: raw.dataType || null,
      status: raw.status !== null && raw.status !== undefined ? Number(raw.status) : null,
    });
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' }, { emitEvent: false });
    this.filterForm.reset({ dataType: null, status: null }, { emitEvent: false });
    this.facade.resetFilter();
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: DocFieldKeyDto): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: DocFieldKeyDto): void {
    if (row.status === 1) {
      this.facade.openFormDialog('edit', row);
    }
  }

  handleDelete(row: DocFieldKeyDto): void {
    if (row.status === 1) {
      this.facade.confirmDelete(row);
    }
  }

  onPageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }
}
