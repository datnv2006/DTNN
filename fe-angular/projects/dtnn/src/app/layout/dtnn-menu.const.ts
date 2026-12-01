import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';

/**
 * `id` của nhóm gốc "Báo cáo" — mỏ neo để `DtnnLayoutComponent` ghép cây báo cáo động vào.
 * Khai ở đây cho 2 bên dùng chung một chuỗi, đừng gõ lại chuỗi ở phía layout.
 */
export const REPORT_MENU_GROUP_ID = 'report-root';

/**
 * Menu động (`MENU_ITEM`, cây nhiều cấp) ghép vào cây tĩnh theo 2 luật ở `DtnnLayoutComponent.loadProcessMenu`:
 * - Nhóm gốc động có `MENU_CODE` trùng 1 SLOT dưới đây ⇒ đứng ĐÚNG VỊ TRÍ slot trong cây tĩnh. Slot chỉ
 *   giữ chỗ: tên, icon và toàn bộ mục con lấy từ DB (đổi 29/09 — trước đó nhóm nhập hàng khai cứng
 *   tên + "Lưu kho", DB chỉ góp mục con). DB không có nhóm đó / gọi API hỏng ⇒ slot không hiện.
 * - Nhóm gốc động còn lại ⇒ chèn thành nhóm mới NGAY TRƯỚC nhóm mỏ neo.
 */
export const DYNAMIC_MENU_SLOT_IDS: readonly string[] = ['NHAP_HANG', 'XUAT_HANG'];
export const DYNAMIC_MENU_ANCHOR_ID = 'document-template-root';

/** Chỗ giữ vị trí cho 1 nhóm menu động — layout lọc bỏ trước khi vẽ, tới khi có dữ liệu thật. */
const dynamicSlot = (id: string): MenuItemPanel => ({ id, dynamicSlot: true });

/**
 * Menu của app DTNN — chỉ những màn app này thực sự có route.
 *
 * File RIÊNG của project. Trước khi tách, mục "Danh mục AP Domain" nằm trong
 * `src/app/layout/management-sidebar/management-sidebar.component.ts` (file đối tác gửi) nên mỗi
 * lần copy base mới là mất mục menu. Khai ở đây thì họ đổi sidebar không ảnh hưởng.
 *
 * Thêm màn mới thì thêm ở đây + `app.routes.ts` của project này — 2 chỗ, đều do bạn sở hữu.
 *
 * ⚠️ Là HÀM chứ không phải `const`, vì `MenuPanelUtil` **sửa thẳng** vào các object item
 * (`active`, `choosed`). Nếu export một mảng dùng chung cấp module thì trạng thái highlight dính
 * lại trên singleton đó, còn sống qua cả lần huỷ/dựng lại layout. Đối tác khai literal ngay trong
 * `signal(...)` nên mỗi instance tự có bản riêng — hàm này giữ đúng ngữ nghĩa đó.
 *
 * ⚠️ Cây này SÂU 3 CẤP (nhóm > nhóm con > màn). `p-panelmenu` lồng bao nhiêu cấp cũng được, nhưng
 * `DtnnLayoutComponent.syncActiveFromUrl` phải duyệt ĐỆ QUY và mở mọi cấp cha — bản cũ chỉ duyệt
 * 2 cấp, để nguyên thì mở link trực tiếp / F5 sẽ không sáng mục nào mà KHÔNG báo lỗi gì.
 *
 * `level: 1` chỉ đặt cho nhóm gốc: `MenuPanelUtil` dùng nó để chặn nhóm gốc trở thành "active".
 * Nhóm con không cần khai — đã có `items` nên util tự bỏ qua rồi.
 */
export function createDtnnMenu(): MenuItemPanel[] {
  return [
    {
      // Trang chủ — mục gốc KHÔNG có con. `/` chỉ sáng khi đúng trang chủ (xem `DtnnLayoutComponent.matchesLeaf`).
      label: 'Việc của tôi',
      icon: 'pi pi-briefcase',
      level: 1,
      routerLink: '/',
    },
    {
      label: 'Danh sách',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_danh_muc', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          // Nhãn theo Document/business/docs/nhap-hang/danh-muc/danh-muc-dung-chung.md (menu id `dm-dung-chung`).
          label: 'Tham số dùng chung',
          routerLink: '/category/ap-domain',
        },
        {
          label: 'Danh sách kho',
          routerLink: '/category/warehouse',
        },
        {
          label: 'Danh sách QCVN - TCVN',
          routerLink: '/category/regulation-type',
        },
        {
          label: 'Danh sách loại hàng hóa',
          routerLink: '/category/goods-category',
        },
        {
          label: 'Danh sách chứng từ',
          routerLink: '/category/doc-type',
        },
        {
          label: 'Danh sách hàng hóa DTQG',
          routerLink: '/category/goods',
        },
        {
          label: 'Quản lý chiến lược',
          routerLink: '/category/strategic-management',
        },
        {
          label: 'Danh sách thuộc tính hàng hóa',
          routerLink: '/category/goods-attribute',
        },
        {
          // Nhãn theo prototype `menu-config.js` (id `dm-to-chuc-giam-dinh`), nằm cuối nhóm Danh mục.
          label: 'Quản lý tổ chức đánh giá sự phù hợp',
          routerLink: '/category/inspection-org',
        },
      ],
    },
    {
      /**
       * Khối "Tra cứu" (TRA_CUU_NAV, ngang cấp Danh mục, đứng ngay sau Danh mục) theo đặc tả 01/10
       * (menu-list.md & tra-cuu-nhat-ky-bao-quan.md).
       */
      label: 'Tra cứu',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_tra_cuu', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        { label: 'Tra cứu hàng tồn kho', routerLink: '/lookup/tra-cuu-hang-ton-kho' },
        { label: 'Tra cứu nhật ký bảo quản', routerLink: '/lookup/tra-cuu-nhat-ky-bao-quan' },
        { label: 'Tra cứu lịch sử biến động hàng', routerLink: '/lookup/tra-cuu-lich-su-bien-dong-hang' },
      ],
    },
    {
      // Khối "Quản lý văn bản" — mục ĐƠN (không menu con), ngang cấp "Quản lý nhập hàng" và đứng ngay trước
      // nó, theo prototype `menu-config.js` (id `ql-van-ban`). Màn: `features/document-management` (route `/document-management`).
      label: 'Quản lý văn bản',
      icon: 'pi pi-folder-open',
      level: 1,
      routerLink: '/document-management',
    },
    // Quản lý nhập hàng: nhóm "Nhập hàng" (quy trình) + "Lưu kho" (Thẻ kho, Thẻ kiểm kê → /storage/*)
    // đều khai ở MENU_ITEM từ 29/09. Route `/storage/*` vẫn khai ở app.routes.ts như cũ.
    dynamicSlot('NHAP_HANG'),
    {
      /**
       * Phân hệ Quản lý chất lượng hàng (`features/quality`).
       *
       * 8 mục PHẲNG, bám thứ tự `CHAT_LUONG_HANG_NAV` của prototype
       * (`Business/modules/nhap-hang-du-tru-quoc-gia/shared/menu-config.js`). "Quy trình kiểm tra
       * kho" và "Kiểm tra chất lượng" là màn CHỨNG TỪ: tab biên bản cố định khai ở AP_DOMAIN
       * `QLCL_TAB_*` (hanx chốt 29/09), không đi menu động như nhập/xuất. Các cấp con cũ
       * (loại hàng / giai đoạn kiểm tra) đã được prototype gộp thành TAB bên trong từng màn, nên
       * ở đây KHÔNG dựng lại cây 3 cấp: thêm cấp con là lệch với bản nghiệp vụ đã chốt.
       */
      label: 'Quản lý chất lượng hàng',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_chat_luong', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        // Nhãn + thứ tự theo prototype 13/10 (`CHAT_LUONG_HANG_NAV`): "Danh mục công việc bảo quản" chuyển từ nhóm
        // Danh mục sang đây (sau "Yêu cầu về nhà kho"); "Tra cứu chứng từ" đổi tên "Quản lý chứng thư".
        { label: 'Yêu cầu về chất lượng hàng', routerLink: '/quality/chi-tieu-chat-luong' },
        { label: 'Yêu cầu về nhà kho', routerLink: '/quality/chi-tieu-kho' },
        { label: 'Danh mục công việc bảo quản', routerLink: '/category/preservation-criteria' },
        { label: 'Kiểm tra kho', routerLink: '/quality/quy-trinh-kiem-tra-kho' },
        { label: 'Kiểm tra chất lượng', routerLink: '/quality/kiem-tra-chat-luong' },
        { label: 'Sổ theo dõi bảo quản', routerLink: '/quality/so-theo-doi-bao-quan' },
        { label: 'Quản lý bảo hành bảo dưỡng', routerLink: '/quality/bao-hanh-bao-duong' },
        { label: 'Quản lý chứng thư', routerLink: '/quality/tra-cuu-chung-tu' },
      ],
    },
    {
      label: 'Bộ/ngành',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_bo_nganh', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        { label: 'Quản lý chất lượng hàng DTQG', routerLink: '/ministry/quan-ly-chat-luong-bo-nganh' },
      ],
    },
    // Quản lý xuất hàng: nhóm động `XUAT_HANG` (MENU_ITEM). Bản tĩnh `/export-management` (màn mock) gỡ 29/09.
    dynamicSlot('XUAT_HANG'),
    {
      // Nhóm này giữ tạm để test form sinh động; cũng là mỏ neo cho nhóm động KHÔNG có slot.
      id: DYNAMIC_MENU_ANCHOR_ID,
      label: 'Biểu mẫu chứng từ',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_chung_tu', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        { label: 'Chứng từ xuất hàng', routerLink: '/document-dynamic/export' },
        { label: 'Chứng từ nhập hàng', routerLink: '/document-dynamic/import' },
      ],
    },
    {
      // 6 màn của phân hệ báo cáo CỐ Ý tách làm 2 nơi, dù cùng route `/report/*` và cùng thư mục
      // `features/report-config`: 2 mục dưới đây là việc người dùng nghiệp vụ làm hằng ngày, 4 mục
      // còn lại là cấu hình một lần của quản trị (nằm ở "Hệ thống > Cấu hình báo cáo").
      // Chôn Xem/Xuất xuống 3 cấp trong "Hệ thống" thì người dùng nghiệp vụ không tìm ra.
      label: 'Báo cáo',
      // `DtnnLayoutComponent` tìm nhóm này THEO `id` để ghép cây báo cáo động vào giữa.
      // Đừng đổi/bỏ `id`, và đừng để layout bám vào chỉ số mảng — thêm bớt nhóm là lệch, im lặng.
      id: REPORT_MENU_GROUP_ID,
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_bao_cao', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        { label: 'Xem/Xuất báo cáo', routerLink: '/report/viewer' },


        // `features/report-config/export-history` — lịch sử XUẤT báo cáo, nên đi cùng Xem/Xuất.
        { label: 'Lịch sử báo cáo', routerLink: '/report/history' },


        /**
         * Màn cây danh mục kho vừa tạo.
         */



      ],
    },
    {
      label: 'Tiến trình',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_tien_trinh_nganh_hang', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          label: 'Quản lý tiến trình',
          routerLink: '/jobrunr/thread-management',
        },
        {
          label: 'Giám sát tiến trình',
          routerLink: '/jobrunr/monitoring',
        },
      ],
    },
    {
      label: 'Hệ thống',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_he_thong', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          label: 'Phân quyền kho',
          routerLink: '/warehouse-permission',
        },
        {
          label: 'Cấu hình ghi nhật ký thay đổi',
          routerLink: '/audit-config',
        },
        {
          label: 'Quản lý phân quyền',
          arrow: true,
          items: [
            {
              label: 'Cấu hình quy tắc',
              routerLink: '/permission-config/rule'
            },
            {
              label: 'Gán quyền dữ liệu',
              routerLink: '/permission-config/assignment'
            },
          ],
        },
        {
          // Thứ tự theo `report-frontend/src/data/menu.json` của repo gốc.
          label: 'Cấu hình báo cáo',
          arrow: true,
          items: [
            { label: 'Kết nối CSDL', routerLink: '/report/connection' },
            { label: 'Cấu hình nguồn API', routerLink: '/report/api-config' },
            { label: 'Nhóm báo cáo', routerLink: '/report/group' },
            { label: 'Quản lý báo cáo', routerLink: '/report/management' },
          ],
        },
        {
          label: 'Quản lý quy trình',
          arrow: true,
          items: [
            {
              label: 'Thiết kế quy trình',
              routerLink: '/workflow/process-list',
            },
          ],
        },
        {
          /**
           * Anh Hà chốt 24/09: điểm kết nối nằm ở "Hệ thống", KHÔNG phải "Danh mục" — đây là cấu
           * hình một lần của quản trị (cùng nhóm với cấu hình nguồn API / quy trình), người dùng
           * nghiệp vụ không đụng tới. Đường dẫn vẫn giữ `/category/...` vì màn do category-service
           * phục vụ, đổi đường dẫn là hỏng link đã chia sẻ mà chẳng được gì.
           */
          label: 'Cấu hình API',
          routerLink: '/category/endpoint-config',
        },
        {
          label: 'Quản lý menu',
          routerLink: '/menu-item',
        },
        {
          // Màn "Từ điển trường" (DOC_FIELD_KEY) — cấu hình nền một lần của quản trị, do
          // category-service phục vụ nên đường dẫn vẫn `/category/...` (cùng lý do với "Cấu hình API").
          label: 'Từ điển trường',
          routerLink: '/category/doc-field-key',
        },
        {
          // Bản ĐẦY ĐỦ 9 tab của "Cấu hình chứng từ" (khối/trường/lưới/luật/lookup/mẫu in/cột
          // danh sách) — route riêng `doc-type-config`, KHÔNG dùng chung với mục "Danh mục chứng
          // từ" ở nhóm "Danh mục" (route `doc-type`, giữ nguyên bản gốc 4 trường, không đụng vào).
          label: 'Cấu hình chứng từ',
          routerLink: '/category/doc-type-config',
        },
         {
          label: 'Quản lý người dùng',
          routerLink: '/users-management',
        },
      ],
    },
  ];
}
