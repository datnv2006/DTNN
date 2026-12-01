import { CommonModule } from '@angular/common';
import { Component, inject, OnInit, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { CmmButtonComponent, CmmInputText, CmmSelectComponent, CmmTextDirective, CmmTextareaDirective, CmmToggleswitchComponent } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { PERMISSION_STATUS } from '../../constants/permission-config.const';
import type { PermissionRuleFormDialogData, PermissionRuleRequest, PermissionStatus } from '../../dto/permission-rule.dto';
import { PermissionRuleService } from '../../services/permission-rule.service';
import { QueryBuilderComponent } from '../query-builder/query-builder.component';

/**
 * Dialog thêm/sửa Rule với Query Builder
 */
@Component({
  selector: 'dtnn-rule-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CmmButtonComponent,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    CmmToggleswitchComponent,
    QueryBuilderComponent,
  ],
  templateUrl: './rule-form-dialog.component.html',
})
export class RuleFormDialogComponent implements OnInit {
  @ViewChild('queryBuilder', { static: false }) queryBuilderRef?: QueryBuilderComponent;

  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(PermissionRuleService);

  readonly data = this.dialogConfig.data as PermissionRuleFormDialogData;
  readonly isEditMode = this.data.mode === 'EDIT';
  
  entityOptions: { value: string; label: string }[] = [];
  fieldOptions: { value: string; label: string; dataType?: string }[] = [];
  loading = false;
  useAdvancedEditor = false; // Toggle giữa Query Builder và JSON editor

  readonly form = this.fb.group({
    entityName: [{ value: '', disabled: this.isEditMode }, Validators.required],
    ruleCode: ['', Validators.required],
    ruleName: ['', Validators.required],
    description: [''],
    ruleJson: ['', Validators.required],
    status: [PERMISSION_STATUS.ACTIVE as PermissionStatus],
  });

  ngOnInit(): void {
    // Load entity tables
    this.service.getEntityTables().subscribe({
      next: (tables) => {
        this.entityOptions = tables.map(t => ({ value: t, label: t }));
      },
    });

    // Fill form nếu edit mode
    if (this.isEditMode && this.data.editData) {
      this.form.patchValue(this.data.editData);
      this.loadFieldsForEntity(this.data.editData.entityName);
    }

    // Listen entity name change để load fields
    this.form.get('entityName')?.valueChanges.subscribe((entityName) => {
      if (entityName) {
        this.loadFieldsForEntity(entityName);
      }
    });
  }

  /**
   * Load danh sách fields của entity để hiển thị trong Query Builder
   */
  private loadFieldsForEntity(entityName: string): void {
    // Reset query builder when entity changes (only in add mode; edit mode locks entity)
    if (!this.isEditMode) {
      this.queryBuilderRef?.resetQueryBuilder();
    }
    this.service.getEntityColumns(entityName).subscribe({
      next: (columns) => {
        this.fieldOptions = columns.map(col => ({
          value: col.field,
          label: `${col.field} (${col.type})`,
          dataType: col.type,
        }));
      },
      error: () => {
        // Không dựng danh sách cột giả: cột giả không có trong bảng sẽ bị BE từ chối
        this.fieldOptions = [];
      },
    });
  }

  /**
   * Toggle giữa Query Builder và Advanced JSON Editor
   */
  toggleEditorMode(): void {
    this.useAdvancedEditor = !this.useAdvancedEditor;
  }

  handleSave(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading = true;
    const payload: PermissionRuleRequest = this.form.getRawValue() as PermissionRuleRequest;

    const request = this.isEditMode
      ? this.service.update(this.data.editData!.id, payload)
      : this.service.create(payload);

    request.subscribe({
      next: () => {
        this.loading = false;
        this.dialogRef.close(true);
      },
      error: () => {
        this.loading = false;
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
