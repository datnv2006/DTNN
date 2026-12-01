import { TemplateRef } from "@angular/core";
import { ColumnDefinition } from "@cdtnn-core/ui";


/** Bảng "Chi tiết công việc bảo quản" (1 dòng, 11 cột) — chi_tieu_so_bq.md. Ô trống hiện "—". */
export const PRESERVATION_CRITERIA_DETAIL_COLUMNS = (
  statusColTemplate: TemplateRef<unknown>,
  dataTypeColTemplate: TemplateRef<unknown>,
  emptyDashColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'preservationCriteria.field.maChiTieu', field: 'maChiTieu', width: '160px', customTemplate: emptyDashColTemplate, index: 1 },
    { header: 'preservationCriteria.field.tenChiTieu', field: 'tenChiTieu', width: '200px', customTemplate: emptyDashColTemplate, index: 2 },
    { header: 'preservationCriteria.field.loaiHang', field: 'loaiHang', width: '130px', customTemplate: emptyDashColTemplate, index: 3 },
    { header: 'preservationCriteria.field.tenHang', field: 'tenHang', width: '130px', customTemplate: emptyDashColTemplate, index: 4 },
    { header: 'preservationCriteria.field.loaiKiemTra', field: 'tenLoaiKiemTra', width: '130px', customTemplate: emptyDashColTemplate, index: 5 },
    { header: 'preservationCriteria.field.loaiChiTieu', field: 'tenLoaiChiTieu', width: '130px', customTemplate: emptyDashColTemplate, index: 6 },
    { header: 'preservationCriteria.field.qcvnTcvn', field: 'qcvnTcvn', width: '220px', customTemplate: emptyDashColTemplate, index: 7 },
    { header: 'preservationCriteria.field.kieuDuLieu', field: 'kieuDuLieu', width: '150px', customTemplate: dataTypeColTemplate, index: 8 },
    { header: 'preservationCriteria.field.donViDo', field: 'donViDo', width: '110px', customTemplate: emptyDashColTemplate, index: 9 },
    {
      header: 'preservationCriteria.field.trangThaiHl',
      field: 'trangThaiHl',
      width: '140px',
      customTemplate: statusColTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 10,
    },
    { header: 'preservationCriteria.field.moTa', field: 'moTa', width: '220px', customTemplate: emptyDashColTemplate, index: 11 },
  ],
];

export const PRESERVATION_CRITERIA_LIST_COLUMNS = (
  statusColTemplate: TemplateRef<unknown>,
  dateColTemplate: TemplateRef<unknown>,
  dataTypeColTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
  emptyDashColTemplate: TemplateRef<unknown>,
  codeColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => {
  return [
    [
      {
        header: 'preservationCriteria.column.maChiTieu',
        field: 'maChiTieu',
        isShowSort: true,
        width: '120px',
        customTemplate: codeColTemplate,
        index: 1
      },
      { header: 'preservationCriteria.column.tenChiTieu', field: 'tenChiTieu', isShowSort: true, width: '220px', index: 2 },
      {
        header: 'preservationCriteria.column.loaiHang',
        field: 'loaiHang',
        isShowSort: true,
        width: '130px',
        customTemplate: emptyDashColTemplate,
        index: 3
      },
      {
        header: 'preservationCriteria.column.tenHang',
        field: 'tenHang',
        isShowSort: true,
        width: '130px',
        customTemplate: emptyDashColTemplate,
        index: 4
      },
      {
        header: 'preservationCriteria.column.loaiKiemTra',
        field: 'tenLoaiKiemTra',
        width: '130px',
        customTemplate: emptyDashColTemplate,
        index: 5
      },
      {
        header: 'preservationCriteria.column.loaiChiTieu',
        field: 'tenLoaiChiTieu',
        width: '130px',
        customTemplate: emptyDashColTemplate,
        index: 6
      },
      {
        header: 'preservationCriteria.column.qcvnTcvn',
        field: 'qcvnTcvn',
        width: '220px',
        customTemplate: emptyDashColTemplate,
        index: 7
      },
      {
        header: 'preservationCriteria.column.kieuDuLieu',
        field: 'kieuDuLieu',
        isShowSort: true,
        width: '150px',
        customTemplate: dataTypeColTemplate,
        index: 8
      },
      {
        header: 'preservationCriteria.column.ngayCapNhat',
        field: 'ngayCapNhat',
        // `dd/MM/yyyy HH:mm:ss` (19 ký tự): core cắt "…" theo bề rộng khai báo, không tự giãn theo nội dung.
        width: '170px',
        noEllipsis: true,
        customTemplate: dateColTemplate,
        index: 9
      },
      {
        header: 'preservationCriteria.column.nguoiCapNhat',
        field: 'nguoiCapNhat',
        width: '130px',
        index: 10
      },
      {
        header: 'common.status',
        field: 'trangThaiHl',
        width: '140px',
        customTemplate: statusColTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 11
      },
      {
        header: 'common.action',
        field: '',
        width: '120px',
        isFrozen: true,
        alignFrozen: 'right',
        customTemplate: actionColTemplate,
        index: 12
      }
    ]
  ];
};
