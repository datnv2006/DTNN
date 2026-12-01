import {
  ChangeDetectionStrategy,
  Component,
  inject,
} from '@angular/core';

import {
  DynamicDialogRef,
} from 'primeng/dynamicdialog';

import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
} from '@cdtnn-core/ui';

@Component({
  selector: 'cdtnn-confirm-exit-dialog',

  standalone: true,

  imports: [
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmTextDirective,
  ],

  templateUrl:
    './confirm-exit-dialog.component.html',

  styleUrl:
    './confirm-exit-dialog.component.scss',

  changeDetection:
    ChangeDetectionStrategy.OnPush,
})
export class ConfirmExitDialogComponent {

  private readonly dialogRef =
    inject(DynamicDialogRef);


  handleCancel(): void {
    this.dialogRef.close(false);
  }


  handleConfirm(): void {
    this.dialogRef.close(true);
  }
}