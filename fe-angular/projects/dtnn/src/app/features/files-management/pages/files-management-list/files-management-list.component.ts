import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, inject, OnInit, TemplateRef, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmTextDirective,
  ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { StoredFile } from '../../dto/files-management.dto';
import { FilesManagementFacade } from '../../files-management.facade';
import { FILES_MANAGEMENT_BUCKET } from '../../files-management.constants';

@Component({
  selector: 'dtnn-files-management-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmTextDirective,
    CDTNNTableModule,
  ],
  templateUrl: './files-management-list.component.html',
  styleUrl: './files-management-list.component.scss',
})
export class FilesManagementListComponent implements OnInit {
  readonly facade = inject(FilesManagementFacade);
  readonly bucket = FILES_MANAGEMENT_BUCKET;
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  readonly pathForm = this.fb.group({ path: [''] });
  readonly columns: ColumnDefinition[][] = [];

  @ViewChild('nameTemplate', { static: true }) nameTemplate!: TemplateRef<unknown>;
  @ViewChild('actionsTemplate', { static: true }) actionsTemplate!: TemplateRef<unknown>;
  @ViewChild('fileInput') private fileInput?: ElementRef<HTMLInputElement>;

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns.push([
      {
        header: 'filesManagement.column.name',
        field: 'name',
        customTemplate: this.nameTemplate,
        index: 1,
      },
      {
        header: 'common.action',
        field: '',
        customTemplate: this.actionsTemplate,
        width: '150px',
        index: 2,
      },
    ]);
    this.facade.init();
  }

  search(): void {
    const path = this.facade.normalizePath(this.pathForm.getRawValue().path ?? '');
    this.pathForm.patchValue({ path: path.endsWith('/') ? path.slice(0, -1) : path });
    this.facade.search(path);
  }

  openEntry(entry: StoredFile): void {
    if (entry.type === 'folder') {
      this.pathForm.patchValue({ path: entry.path.endsWith('/') ? entry.path.slice(0, -1) : entry.path });
      this.facade.search(entry.path);
    }
  }

  goToParentFolder(): void {
    let path = this.facade.folderPath();
    while (path.endsWith('/')) {
      path = path.slice(0, -1);
    }

    if (!path) {
      return;
    }

    const lastSeparator = path.lastIndexOf('/');
    const parentPath = lastSeparator === -1 ? '' : path.slice(0, lastSeparator);
    this.pathForm.patchValue({ path: parentPath });
    this.facade.search(parentPath);
  }

  refresh(): void {
    this.facade.search(this.facade.folderPath());
  }

  chooseFiles(): void {
    this.fileInput?.nativeElement.click();
  }

  upload(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.facade.upload(input.files);
    input.value = '';
  }

  download(file: StoredFile): void {
    this.facade.download(file);
  }

  preview(file: StoredFile): void {
    this.facade.preview(file);
  }
}
