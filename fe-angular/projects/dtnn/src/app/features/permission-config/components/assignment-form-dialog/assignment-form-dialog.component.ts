import { CommonModule } from '@angular/common';
import { Component, inject, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import {
  CmmButtonComponent,
  CmmInputnumberComponent,
  CmmInputText,
  CmmRadiobuttonComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmToggleswitchComponent,
} from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { PERMISSION_STATUS } from '../../constants/permission-config.const';
import type { GroupOption, PermissionAssignmentFormDialogData, PermissionAssignmentRequest, RuleOption } from '../../dto/permission-assignment.dto';
import type { PermissionStatus, SubjectType } from '../../dto/permission-rule.dto';
import { PermissionAssignmentService } from '../../services/permission-assignment.service';
import { type PermissionDomainOption, PermissionDomainService } from '../../services/permission-domain.service';
import { PermissionRuleService } from '../../services/permission-rule.service';

/**
 * Dialog thêm/sửa Assignment
 */
@Component({
  selector: 'dtnn-assignment-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CmmButtonComponent,
    CmmInputText,
    CmmInputnumberComponent,
    CmmRadiobuttonComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CmmToggleswitchComponent,
  ],
  templateUrl: './assignment-form-dialog.component.html',
})
export class AssignmentFormDialogComponent implements OnInit {
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly fb = inject(FormBuilder);
  private readonly assignmentService = inject(PermissionAssignmentService);
  private readonly ruleService = inject(PermissionRuleService);
  private readonly domainService = inject(PermissionDomainService);

  readonly data = this.dialogConfig.data as PermissionAssignmentFormDialogData;
  readonly isEditMode = this.data.mode === 'EDIT';
  /** GROUP/USER đang tắt ở AP_DOMAIN theo quyết định PM (2026-09) — bật lại bằng STATUS, không sửa code */
  subjectTypeOptions: PermissionDomainOption<SubjectType>[] = [];

  entityOptions: { value: string; label: string }[] = [];
  groupOptions: GroupOption[] = [];
  ruleOptions: RuleOption[] = [];
  loading = false;
  showSubjectDropdown = false;
  currentSubjectType: SubjectType = 'GLOBAL';

  readonly form = this.fb.group({
    subjectType: ['GLOBAL' as SubjectType, Validators.required],
    subjectId: [null as string | null],
    entityName: ['', Validators.required],
    ruleId: [null as number | null, Validators.required],
    priority: [100, [Validators.required, Validators.min(0)]],
    status: [PERMISSION_STATUS.ACTIVE as PermissionStatus],
  });

  ngOnInit(): void {
    this.domainService.getSubjectTypes().subscribe((options) => {
      this.subjectTypeOptions = options;
    });

    // Load entity tables
    this.ruleService.getEntityTables().subscribe({
      next: (tables) => {
        this.entityOptions = tables.map(t => ({ value: t, label: t }));
      },
    });

    // GROUP đang pending (xem pendingSubjectTypes) nên không load available-groups ở đây.

    // Listen subjectType change
    this.form.get('subjectType')?.valueChanges.subscribe((type) => {
      this.currentSubjectType = type as SubjectType;
      this.showSubjectDropdown = type !== 'GLOBAL';
      
      // Reset subjectId when change type
      this.form.patchValue({ subjectId: null });
      
      // Update validator
      if (type === 'GLOBAL') {
        this.form.get('subjectId')?.clearValidators();
      } else {
        this.form.get('subjectId')?.setValidators(Validators.required);
      }
      this.form.get('subjectId')?.updateValueAndValidity();
    });

    // Listen entityName change -> load rules
    this.form.get('entityName')?.valueChanges.subscribe((entityName) => {
      if (entityName) {
        this.assignmentService.getRulesByEntity(entityName).subscribe({
          next: (rules) => {
            this.ruleOptions = rules;
          },
        });
      } else {
        this.ruleOptions = [];
      }
      this.form.patchValue({ ruleId: null });
    });

    // Fill form nếu edit mode
    if (this.isEditMode && this.data.editData) {
      const editData = this.data.editData;
      this.form.patchValue({
        subjectType: editData.subjectType,
        subjectId: editData.subjectId,
        entityName: editData.entityName,
        ruleId: editData.ruleId,
        priority: editData.priority,
        status: editData.status,
      });

      // Load rules for entity
      if (editData.entityName) {
        this.assignmentService.getRulesByEntity(editData.entityName).subscribe({
          next: (rules) => {
            this.ruleOptions = rules;
          },
        });
      }
    }
  }

  handleSave(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading = true;
    const payload: PermissionAssignmentRequest = this.form.getRawValue() as PermissionAssignmentRequest;

    const editData = this.isEditMode ? this.data.editData : undefined;
    const request = editData
      ? this.assignmentService.update(editData.id, payload)
      : this.assignmentService.create(payload);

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

  getGroupLabel(group: GroupOption): string {
    const indent = '　'.repeat((group.level ?? 0) * 2);
    return `${indent}${group.name} (${group.code})`;
  }
}
