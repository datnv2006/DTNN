import {
  ChangeDetectionStrategy,
  Component,
  inject,
  OnInit,
  signal,
} from '@angular/core';

import { CommonModule } from '@angular/common';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';

import {
  TranslatePipe,
  TranslateService,
} from '@ngx-translate/core';

import {
  DynamicDialogConfig,
  DynamicDialogRef,
} from 'primeng/dynamicdialog';

import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';

import { DossierTypeService } from '../../services/dossier-type.service';

import { DossierTypeFormDialogData } from '../../dto/dossier-type.dto';

import { DossierTypeRequest } from '../../dto/dossier-type.dto';

@Component({
  selector: 'cdtnn-dossier-type-form-dialog',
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
    ValidationDirective,
  ],

  templateUrl: './dossier-type-form-dialog.component.html',

  styleUrl: './dossier-type-form-dialog.component.scss',

  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DossierTypeFormDialogComponent implements OnInit {

  private readonly fb = inject(FormBuilder);

  private readonly service = inject(DossierTypeService);

  private readonly translate = inject(TranslateService);

  private readonly dialogConfig =
    inject(DynamicDialogConfig);

  private readonly dialogRef =
    inject(DynamicDialogRef);

  private readonly toastService =
    inject(ToastService);

  private readonly dialogData =
    this.dialogConfig.data as
      | DossierTypeFormDialogData
      | undefined;

  readonly mode =
    this.dialogData?.mode ?? 'add';

  readonly editData =
    this.dialogData?.editData;

  readonly isEdit =
    this.mode === 'edit';

  readonly submitting =
    signal(false);

  readonly title =
    this.mode === 'edit'
      ? 'dossierType.form.editTitle'
      : this.mode === 'copy'
        ? 'dossierType.form.copyTitle'
        : 'dossierType.form.addTitle';

  readonly form = this.fb.group({

    code: [
      {
        value: '',
        disabled: this.isEdit,
      },
      Validators.required,
    ],

    name: [
      '',
      Validators.required,
    ],

    processCode: [
      '',
      Validators.required,
    ],

    status: [
      1 as number | null,
      Validators.required,
    ],

  });

  ngOnInit(): void {
    this.applyInitialData();
  }

  private applyInitialData(): void {

    const editData = this.editData;

    if (!editData) {
      return;
    }

    this.form.patchValue({

      code:
        this.mode === 'copy'
          ? ''
          : editData.code,

      name:
        editData.name,

      processCode:
        editData.processCode ?? '',

      status:
        this.mode === 'copy'
          ? 1
          : editData.status,

    });
  }

  handleSubmit(): void {

    if (this.form.invalid) {

      this.form.markAllAsTouched();

      return;
    }

    const raw =
      this.form.getRawValue();

    const payload: DossierTypeRequest = {

      code:
        raw.code ?? '',

      name:
        raw.name ?? '',

      processCode:
        raw.processCode ?? '',

      status:
        raw.status ?? 1,

    };

    this.submitting.set(true);

    const request =
      this.isEdit && this.editData

        ? this.service.update({
            ...payload,
            dossierTypeId:
              this.editData.dossierTypeId,
          })

        : this.service.create(payload);

    request.subscribe({

      next: (result) => {

        this.submitting.set(false);

        this.dialogRef.close(result);

      },

      error: (err) => {

        this.submitting.set(false);

        const fallbackKey =
          this.isEdit
            ? 'common.updateFailed'
            : 'common.createFailed';

        this.toastService.error(
          err?.error?.error ||
          err?.error?.message ||
          this.translate.instant(fallbackKey)
        );
      },

    });
  }

  handleCancel(): void {

    this.dialogRef.close(null);

  }
}