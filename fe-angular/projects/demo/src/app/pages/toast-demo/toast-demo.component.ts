import { Component, inject } from '@angular/core';
import { CmmButtonComponent, CmmTypepographyModule, ToastComponent, ToastService, ToastSeverity } from '@cdtnn-core/ui';
import { MessageService } from 'primeng/api';

@Component({
  selector: 'app-toast-demo',
  imports: [CmmButtonComponent, ToastComponent, CmmTypepographyModule],
  templateUrl: './toast-demo.component.html',
  providers: [MessageService, ToastService]
})
export class ToastDemoComponent {
  private readonly toastService = inject(ToastService);
  showSuccessToast(type: ToastSeverity) {
    this.toastService.show({
      severity: type,
      summary: 'Success',
      detail: 'This is a success toast message.',
      life: 3000
    });
  }

  showToastWithAvatar(type: ToastSeverity) {
    this.toastService.withAvatar(type, 'Info', 'This is an info toast message with avatar.', 'https://i.pravatar.cc/40'
    );
  }
  showToastWithAction(type: ToastSeverity) {
    this.toastService.withAction(type, 'Warning', 'This is a warning toast message with action.', 'View', () => {
      console.log('Undo action clicked!');
    });
  }
}
