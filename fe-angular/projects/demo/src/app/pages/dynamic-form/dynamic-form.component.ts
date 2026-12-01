import { Component } from '@angular/core';
import { CmmDynamicFormModule } from '@cdtnn-core/ui';
import { MultiColumnFormWrapperComponent } from './examples/multi-column-form-wrapper.component';

@Component({
  selector: 'app-dynamic-form',
  imports: [CmmDynamicFormModule, MultiColumnFormWrapperComponent],
  templateUrl: './dynamic-form.component.html',
})
export class DynamicFormComponent {

}
