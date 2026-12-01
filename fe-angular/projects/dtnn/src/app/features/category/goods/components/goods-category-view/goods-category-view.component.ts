import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { CmmHeadingDirective, CmmInputText, CmmTextareaDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { GoodsCategoryTreeNode } from '../../dto/goods.dto';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  selector: 'cdtnn-goods-category-view',
  standalone: true,
  imports: [TranslatePipe, CmmHeadingDirective, CmmInputText, CmmTextareaDirective, CmmTextDirective],
  templateUrl: './goods-category-view.component.html',
  styleUrl: './goods-category-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsCategoryViewComponent {
  @Input() category: GoodsCategoryTreeNode | null = null;
}
