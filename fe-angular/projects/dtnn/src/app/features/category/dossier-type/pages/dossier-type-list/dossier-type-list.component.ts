import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  TemplateRef,
  ViewChild,
} from '@angular/core';

import { CommonModule } from '@angular/common';

import {
  FormBuilder,
  ReactiveFormsModule,
} from '@angular/forms';

import { TranslatePipe } from '@ngx-translate/core';

import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  ColumnDefinition,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';

import { DossierTypeFacade } from '../../dossier-type.facade';

import { DossierType } from '../../dto/dossier-type.dto';

import {
  DOSSIER_TYPE_PAGE_SIZE_OPTIONS,
} from '../../constants/dossier-type.const';

import {
  DOSSIER_TYPE_LIST_COLUMNS,
} from './dossier-type-list.const';

@Component({
  selector: 'cdtnn-dossier-type-list',
  standalone: true,

  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,

    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,

    CDTNNTableModule,
    CDTNNPaginatorModule,

    StatusBadgeDirective,
  ],

  templateUrl: './dossier-type-list.component.html',

  styleUrl: './dossier-type-list.component.scss',

  changeDetection: ChangeDetectionStrategy.OnPush,

  providers: [
    DossierTypeFacade,
  ],
})
export class DossierTypeListComponent implements OnInit {

  readonly facade = inject(DossierTypeFacade);

  private readonly fb = inject(FormBuilder);

  private readonly destroyRef =
    inject(DestroyRef);


  @ViewChild('statusColTemplate', {
    static: true,
  })
  statusColTemplate!: TemplateRef<unknown>;


  @ViewChild('actionColTemplate', {
    static: true,
  })
  actionColTemplate!: TemplateRef<unknown>;


  readonly pageSizeOptions =
    DOSSIER_TYPE_PAGE_SIZE_OPTIONS;


  readonly filterForm = this.fb.group({

    code: [''],

    name: [''],

    processCode: [''],

    status: [
      null as number | null,
    ],

  });


  columns: ColumnDefinition[][] = [];


  constructor() {

    this.destroyRef.onDestroy(() => {
      this.facade.destroy();
    });

  }


  ngOnInit(): void {

    this.columns =
      DOSSIER_TYPE_LIST_COLUMNS(
        this.statusColTemplate,
        this.actionColTemplate,
      );

    this.facade.init();

  }


  handleSearch(): void {

    const raw =
      this.filterForm.getRawValue();

    this.facade.search({
      code: raw.code?.trim() || null,
      name: raw.name?.trim() || null,
      processCode: raw.processCode?.trim() || null,
      status: raw.status,
    });

  }


  handleReset(): void {

    this.filterForm.reset({
      code: '',
      name: '',
      processCode: '',
      status: null,
    });

    this.facade.resetFilter();

  }


  handlePageChange(
    event: CDTNNPaginatorState,
  ): void {

    this.facade.changePage(event);

  }


  handleAdd(): void {

    this.facade.openFormDialog('add');

  }


  handleEdit(row: DossierType): void {

    this.facade.openFormDialog(
      'edit',
      row,
    );

  }


  handleCopy(row: DossierType): void {

    this.facade.openFormDialog(
      'copy',
      row,
    );

  }


  handleDelete(row: DossierType): void {

    this.facade.confirmDelete(row);

  }

}