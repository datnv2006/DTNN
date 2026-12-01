import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, ContentChild, input, output, TemplateRef } from '@angular/core';
import { BaseImage } from '@core/base/image';
import { MenuItem } from 'primeng/api';
import { BadgeModule } from 'primeng/badge';
import { PanelMenu } from 'primeng/panelmenu';
import { Ripple } from 'primeng/ripple';
export type MenuItemPanel = MenuItem & { img?: BaseImage };
@Component({
  selector: 'cdtnn-menu-panel',
  imports: [PanelMenu, BadgeModule, Ripple, CommonModule],
  templateUrl: './menu-panel.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MenuPanelComponent {
  items = input.required<MenuItemPanel[]>();
  clickItem = output<MenuItem>();
  multiple = input<boolean>(false);
  @ContentChild('menuItemTemplate') menuItemTemplate!: TemplateRef<any>;

  handleClickItem(item: MenuItem) {
    this.clickItem.emit(item);
  }
}
