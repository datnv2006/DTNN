import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột màn Điểm kết nối.
 *
 * <p>Cột "Dùng ở" đếm chỗ đang trỏ vào điểm này qua MÃ: khóa trường, trường và lưới của loại
 * chứng từ, và khối lấy dữ liệu. Không có khóa ngoại nào giữ cho các tham chiếu đó đúng, nên đây
 * là chỗ duy nhất nhìn ra một điểm còn ai dùng trước khi ngừng hoạt động nó.
 */
export const ENDPOINT_CONFIG_LIST_COLUMNS = (
  nameTemplate: TemplateRef<unknown>,
  typeTemplate: TemplateRef<unknown>,
  authTemplate: TemplateRef<unknown>,
  cacheTemplate: TemplateRef<unknown>,
  usedByTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'Mã điểm kết nối',
      field: 'code',
      isShowSort: true,
      width: '220px',
      index: 1,
    },
    {
      header: 'Tên gọi',
      field: 'name',
      isShowSort: true,
      customTemplate: nameTemplate,
      index: 2,
    },
    {
      header: 'Loại',
      field: 'endpointType',
      width: '220px',
      customTemplate: typeTemplate,
      index: 3,
    },
    {
      header: 'Xác thực',
      field: 'authType',
      width: '150px',
      customTemplate: authTemplate,
      index: 4,
    },
    {
      header: 'Cache',
      field: 'cacheTtlSec',
      width: '110px',
      customTemplate: cacheTemplate,
      index: 5,
    },
    {
      header: 'Dùng ở',
      field: 'usedByCount',
      width: '120px',
      customTemplate: usedByTemplate,
      index: 6,
    },
    {
      header: 'Trạng thái',
      field: 'active',
      width: '130px',
      customTemplate: statusTemplate,
      index: 7,
    },
    {
      header: 'Thao tác',
      field: 'action',
      width: '140px',
      customTemplate: actionTemplate,
      index: 8,
    },
  ],
];
