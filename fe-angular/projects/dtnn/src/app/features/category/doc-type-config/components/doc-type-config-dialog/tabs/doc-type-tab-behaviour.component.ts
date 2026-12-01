import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { CmmCheckboxComponent } from '@cdtnn-core/ui';
import { type ConfigSelectOption, ConfigSelectComponent } from '@components/config-select/config-select.component';
import { EndpointConfigService } from '@features/category/endpoint-config/services/endpoint-config.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import { catchError, map, of } from 'rxjs';
import { STOCK_EFFECT_OPTIONS, STOCK_POST_ON_OPTIONS } from '../../../../doc-type/constants/doc-type.const';
import type { DocType } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-behaviour',
  standalone: true,
  imports: [CommonModule, TranslatePipe, ConfigSelectComponent, CmmCheckboxComponent],
  templateUrl: './doc-type-tab-behaviour.component.html',
  styleUrl: './doc-type-tab-behaviour.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabBehaviourComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);
  private readonly endpointService = inject(EndpointConfigService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly stockEffectOptions = STOCK_EFFECT_OPTIONS;
  readonly stockPostOnOptions = STOCK_POST_ON_OPTIONS;
  /** Ô chọn (`cdtnn-config-select` → `cmm-select`) đọc thẳng `label`, không tự dịch — dịch sẵn trước khi truyền vào `options`. */
  readonly stockEffectSelectOptions = translateOptions(this.translate, STOCK_EFFECT_OPTIONS);
  readonly stockPostOnSelectOptions = translateOptions(this.translate, STOCK_POST_ON_OPTIONS);

  /** Ô "Ký qua QLVB" (hanx 12/10): điểm kết nối "Gửi đi" đang hoạt động; trống = ký trong hệ thống. */
  readonly extSignOptions = toSignal(
    this.endpointService.active('EXTERNAL_SEND').pipe(
      map((list): ConfigSelectOption[] => list.map((e) => ({ value: e.code, label: `${e.name} (${e.code})` }))),
      catchError(() => of<ConfigSelectOption[]>([])),
    ),
    { initialValue: [] as ConfigSelectOption[] },
  );

  patch(patch: Partial<DocType>): void {
    this.store.patchHeader(patch);
  }

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }
}
