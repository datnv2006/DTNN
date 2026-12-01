import { Routes } from '@angular/router';

export const CATEGORY_ROUTES: Routes = [
  {
    path: 'ap-domain',
    loadChildren: () =>
      import('./ap-domain/ap-domain.routes').then(
        (module) => module.AP_DOMAIN_ROUTES,
      ),
  },

  /**
   * Khi người dùng truy cập /category/warehouse,
   * Angular tải WAREHOUSE_ROUTES.
   */
  {
    path: 'warehouse',
    loadChildren: () =>
      import('./warehouse/warehouse.routes').then(
        (module) => module.WAREHOUSE_ROUTES,
      ),
  },
  {
    path: 'goods-category',
    loadChildren: () => import('./goods-category/goods-category.routes').then((m) => m.GOODS_CATEGORY_ROUTES),
  },
  {
    path: 'regulation-type',
    loadChildren: () => import('./regulation-type/regulation-type.routes').then((m) => m.REGULATION_TYPE_ROUTES),
  },
  {
    path: 'endpoint-config',
    loadChildren: () =>
      import('./endpoint-config/endpoint-config.routes').then((m) => m.ENDPOINT_CONFIG_ROUTES),
  },
  {
    path: 'menu-item',
    redirectTo: '/menu-item',
    pathMatch: 'full',
  },
  {
    path: 'doc-type',
    loadChildren: () => import('./doc-type/doc-type.routes').then((m) => m.DOC_TYPE_ROUTES),
  },
  {
    // Bản đầy đủ 9 tab của "Danh mục chứng từ" — chỉ vào từ menu "Hệ thống". Route `doc-type` ở
    // trên vẫn là màn gốc (4 trường) cho menu "Danh mục", giữ nguyên không đụng vào.
    path: 'doc-type-config',
    loadChildren: () => import('./doc-type-config/doc-type-config.routes').then((m) => m.DOC_TYPE_CONFIG_ROUTES),
  },
  {
    path: 'goods',
    loadChildren: () => import('./goods/goods.routes').then((m) => m.GOODS_ROUTES),
  },
  {
    path: 'strategic-management',
    loadChildren: () => import('./strategic-management/strategic-management.routes').then((m) => m.STRATEGIC_MANAGEMENT_ROUTES)
  },
  {
    path: 'goods-attribute',
    loadChildren: () => import('./goods-attribute/goods-attribute.routes').then((m) => m.GOODS_ATTRIBUTE_ROUTES),
  },
  {
    path: 'goods-component',
    loadChildren: () => import('./goods-component/goods-component.routes').then((m) => m.GOODS_COMPONENT_ROUTES),
  },
  {
    path: 'doc-field-key',
    loadChildren: () => import('./doc-field-key/doc-field-key.routes').then((m) => m.DOC_FIELD_KEY_ROUTES),
  },
  {
    path: 'preservation-criteria',
    loadChildren: () =>
      import('./preservation-criteria/preservation-criteria.routes').then(
        (m) => m.PRESERVATION_CRITERIA_ROUTES,
      ),
  },
  {
    path: 'inspection-org',
    loadChildren: () => import('./inspection-org/inspection-org.routes').then((m) => m.INSPECTION_ORG_ROUTES),
  },
];
