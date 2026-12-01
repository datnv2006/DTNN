import { Routes } from '@angular/router';

import { WarehouseFacade } from './warehouse.facade';
import { WarehouseService } from './services/warehouse.service';
import { WarehouseStore } from './store/warehouse.store';

/**
 * Route riêng của tính năng Danh mục kho.
 */
export const WAREHOUSE_ROUTES: Routes = [
    {
        // Đường dẫn rỗng vì route cha đã là /category/warehouse.
        path: '',

        /**
         * Chỉ tải Page Component khi người dùng mở route.
         */
        loadComponent: () =>
            import(
                './Page/warehouse-management/warehouse-management.component'
            ).then(
                (module) =>
                    module.WarehouseManagementComponent,
            ),

        /**
         * Service, Store và Facade chỉ tồn tại trong route này.
         *
         * Khi người dùng rời màn hình, instance của chúng
         * sẽ được giải phóng.
         */
        providers: [
            WarehouseService,
            WarehouseStore,
            WarehouseFacade,
        ],
    },
];