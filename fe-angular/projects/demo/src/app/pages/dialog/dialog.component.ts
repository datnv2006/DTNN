import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CommonDialogService,
  DialogDeleteComponent,
  DialogConfirmComponent,
  DIALOG_ICON_ENUM
} from '@cdtnn-core/ui';

@Component({
  selector: 'app-dialog',
  imports: [CmmButtonComponent],
  templateUrl: './dialog.component.html',
})
export class DialogComponent {
  dialogService = inject(CommonDialogService);

  handleDeleteDemo() {
    const dialog = this.dialogService.openDialogWithRef(DialogDeleteComponent, {
      titleConfirm: 'Xóa mục này?',
      descriptionConfirm:
        'Bạn có chắc chắn muốn xóa mục <strong>ABC_123</strong> không? Hành động này không thể hoàn tác.',
      btnConfirmLabel: 'Xác nhận',
      btnCancelLabel: 'Hủy bỏ',
      dragable: true,
      hint: 'Lưu ý rằng sau khi xóa, bạn sẽ không thể truy cập lại người dùng này.',
      iconType: DIALOG_ICON_ENUM.DELETE, // default is 'delete'

      closeHandler: () => {
        dialog.close();
      },
      submitHandler: () => {
        console.log('Deleted');
        dialog.close();
      },
      reasonLabel: 'Lý do',
      formGrDelete: new FormGroup({
        reason: new FormControl('', [Validators.required]),
      }),
    });
  }
  handleShowCommonDialog() {
     const dialog = this.dialogService.openDialogWithRef(DialogConfirmComponent, {
      title: 'Xóa mục này?',
      description:
        'Bạn có chắc chắn muốn xóa mục <strong>ABC_123</strong> không? Hành động này không thể hoàn tác.',
      btnConfirmLabel: 'Xác nhận',
      btnCancelLabel: 'Hủy bỏ',
      dragable: true,
      iconType: DIALOG_ICON_ENUM.INFO, // default is 'delete'

      closeHandler: () => {
        dialog.close();
      },
      submitHandler: () => {
        console.log('Deleted');
        dialog.close();
      },
      reasonLabel: 'Lý do',
      formGrDelete: new FormGroup({
        reason: new FormControl('', [Validators.required]),
      }),
    });
  }
  
}
