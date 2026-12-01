import type { BaseImage } from '@core/base/image';
import type { MenuItem } from 'primeng/api';

/** Mục menu của app (dữ liệu cho `cdtnn-shell-sidebar` / `cdtnn-shell-frame`) — `MenuItem` kèm ảnh icon. */
export type MenuItemPanel = MenuItem & { img?: BaseImage };
