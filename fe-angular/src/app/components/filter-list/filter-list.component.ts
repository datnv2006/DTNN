import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { FormGroup } from '@angular/forms';
import { DynamicFormItem, CmmDynamicFormModule } from '@cdtnn-core/ui';
import { Button } from 'primeng/button';

export type FilterListComponentProps = {
  config: DynamicFormItem[];
  submitLabel?: string;
  resetLabel?: string;
};
@Component({
  selector: 'cdtnn-filter-list',
  imports: [CmmDynamicFormModule, Button],
  templateUrl: './filter-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  standalone: true,
})
export class FilterListComponent {
  props = input.required<FilterListComponentProps>();
  computedProps = computed(() => {
    return {
      submitLabel: 'Search',
      resetLabel: 'Reset',
      ...this.props(),
    };
  });

  searchEvent = output<Record<string, unknown>>();
  resetEvent = output<void>();

  handleSearch(form: FormGroup): void {
    this.searchEvent.emit(form.value);
  }

  handleReset(form: FormGroup): void {
    form.reset();
    this.resetEvent.emit();
  }
}
