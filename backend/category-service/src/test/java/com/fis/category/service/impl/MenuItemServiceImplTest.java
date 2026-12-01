package com.fis.category.service.impl;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.MenuItemProcessDto;
import com.fis.category.entity.DocType;
import com.fis.category.entity.MenuItem;
import com.fis.category.entity.MenuItemProcess;
import com.fis.category.model.mapper.MenuItemMapper;
import com.fis.category.repository.DocTypeRepository;
import com.fis.category.repository.MenuItemProcessRepository;
import com.fis.category.repository.MenuItemRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests cho MenuItemServiceImpl.
 *
 * @author system
 * @since 2026-09-24
 */
class MenuItemServiceImplTest {

    private MenuItemRepository menuItemRepository;
    private MenuItemProcessRepository processRepository;
    private DocTypeRepository docTypeRepository;
    private MenuItemServiceImpl service;

    @Nested
    @DisplayName("Cây menu runtime (getTree)")
    class TreeTests {

        private MenuItem item(long id, String code, String parent, String module, int sort, Integer status) {
            return MenuItem.builder().menuItemId(id).menuCode(code).parentCode(parent).label(code)
                    .moduleCode(module).sortOrder(sort).status(status).build();
        }

        private MenuItemProcess proc(String menu, String goods, String method, int sort, Integer status) {
            return MenuItemProcess.builder().menuCode(menu).categoryCode(goods).method(method)
                    .processKey(menu + "_" + method).sortOrder(sort).status(status).build();
        }

        @BeforeEach
        void seed() {
            when(menuItemRepository.findAll()).thenReturn(List.of(
                    item(1, "XUAT_HANG", null, "XUAT_HANG", 2, 1),
                    item(2, "NHAP_HANG", null, "NHAP_HANG", 1, 1),
                    item(3, "NHAP_HANG_QT", "NHAP_HANG", "NHAP_HANG", 2, 1),
                    item(4, "NHAP_AN", "NHAP_HANG", "NHAP_HANG", 1, 0),
                    item(5, "NHOM_AN", null, "CHAT_LUONG", 3, 0),
                    item(6, "CON_CUA_NHOM_AN", "NHOM_AN", "CHAT_LUONG", 1, 1),
                    item(7, "XUAT_HANG_QT", "XUAT_HANG", "XUAT_HANG", 1, null),
                    item(8, "NHAP_LUU_KHO", "NHAP_HANG", "NHAP_HANG", 3, 1),
                    item(9, "NHAP_THE_KHO", "NHAP_LUU_KHO", "NHAP_HANG", 1, 1)));
            when(processRepository.findByMenuCodeIn(anyList())).thenReturn(List.of(
                    proc("NHAP_HANG_QT", "LT", "NHAP_DTHAU", 1, 1),
                    proc("NHAP_HANG_QT", "LT", "NHAP_TTIEP", 2, 0),
                    proc("XUAT_HANG_QT", "VT", "XUAT_XBAN", 1, 1)));
        }

        @Test
        @DisplayName("Chỉ mục hiện, nhóm gốc xếp theo sortOrder, ẩn nhóm là ẩn cả nhánh")
        void getTree_visibleOnlySortedAndNested() {
            List<MenuItemDto> tree = service.getTree(null);

            assertThat(tree).extracting(MenuItemDto::getCode).containsExactly("NHAP_HANG", "XUAT_HANG");
            assertThat(tree.get(0).getChildren()).extracting(MenuItemDto::getCode)
                    .containsExactly("NHAP_HANG_QT", "NHAP_LUU_KHO");
            // Cây nhiều cấp: Quản lý nhập hàng > Lưu kho > Thẻ kho
            assertThat(tree.get(0).getChildren().get(1).getChildren()).extracting(MenuItemDto::getCode)
                    .containsExactly("NHAP_THE_KHO");
            assertThat(tree.get(1).getChildren()).extracting(MenuItemDto::getCode).containsExactly("XUAT_HANG_QT");
        }

        @Test
        @DisplayName("Tổ hợp ngừng dùng (STATUS=0) không lên cây")
        void getTree_dropsInactiveProcs() {
            MenuItemDto nhap = service.getTree(null).get(0).getChildren().get(0);

            assertThat(nhap.getProcs()).extracting(MenuItemProcessDto::getMethod).containsExactly("NHAP_DTHAU");
            assertThat(nhap.getProcCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("Lọc theo phân hệ, không phân biệt hoa thường")
        void getTree_filterByModule() {
            List<MenuItemDto> tree = service.getTree(" xuat_hang ");

            assertThat(tree).extracting(MenuItemDto::getCode).containsExactly("XUAT_HANG");
            assertThat(tree.get(0).getChildren().get(0).getProcs()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Cây nhiều cấp: chọn nhóm cha")
    class ParentTests {

        private MenuItem group(long id, String code, String parent) {
            return MenuItem.builder().menuItemId(id).menuCode(code).parentCode(parent).label(code)
                    .moduleCode("NHAP_HANG").sortOrder(1).status(1).build();
        }

        @Test
        @DisplayName("Cho phép cha là nhóm cấp 2 (Lưu kho)")
        void create_underLevel2Group_success() {
            MenuItem luuKho = group(8L, "NHAP_LUU_KHO", "NHAP_HANG");
            when(menuItemRepository.existsByMenuCode("NHAP_THE_KHO")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_LUU_KHO")).thenReturn(true);
            when(menuItemRepository.findByMenuCode("NHAP_LUU_KHO")).thenReturn(Optional.of(luuKho));
            when(menuItemRepository.save(any(MenuItem.class))).thenAnswer(inv -> {
                MenuItem m = inv.getArgument(0);
                m.setMenuItemId(9L);
                return m;
            });
            when(menuItemRepository.findById(9L)).thenReturn(Optional.of(group(9L, "NHAP_THE_KHO", "NHAP_LUU_KHO")));

            MenuItemDto dto = MenuItemDto.builder().code("NHAP_THE_KHO").parentCode("NHAP_LUU_KHO").label("Thẻ kho")
                    .moduleCode("NHAP_HANG").route("/storage/the-kho").sortOrder(1).status(1).build();

            assertThat(service.create(dto).getCode()).isEqualTo("NHAP_THE_KHO");
        }

        @Test
        @DisplayName("Chặn cha là mục đang mở màn (có ROUTE)")
        void create_underScreenItem_throws() {
            MenuItem theKho = group(9L, "NHAP_THE_KHO", "NHAP_LUU_KHO");
            theKho.setRoute("/storage/the-kho");
            when(menuItemRepository.existsByMenuCode("CON")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_THE_KHO")).thenReturn(true);
            when(menuItemRepository.findByMenuCode("NHAP_THE_KHO")).thenReturn(Optional.of(theKho));

            MenuItemDto dto = MenuItemDto.builder().code("CON").parentCode("NHAP_THE_KHO").label("Con")
                    .moduleCode("NHAP_HANG").build();

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("menuItem.validation.parent.notGroup");
            verify(menuItemRepository, never()).save(any(MenuItem.class));
        }

        @Test
        @DisplayName("Chặn vòng lặp: đặt nhóm làm con của chính cháu nó")
        void update_cycle_throws() {
            MenuItem a = group(1L, "A", null);
            MenuItem b = group(2L, "B", "A");
            MenuItem c = group(3L, "C", "B");
            when(menuItemRepository.findById(1L)).thenReturn(Optional.of(a));
            when(menuItemRepository.existsByMenuCodeAndIdNot("A", 1L)).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("C")).thenReturn(true);
            when(menuItemRepository.findByMenuCode("A")).thenReturn(Optional.of(a));
            when(menuItemRepository.findByMenuCode("B")).thenReturn(Optional.of(b));
            when(menuItemRepository.findByMenuCode("C")).thenReturn(Optional.of(c));

            MenuItemDto dto = MenuItemDto.builder().id(1L).code("A").parentCode("C").label("A")
                    .moduleCode("NHAP_HANG").build();

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("menuItem.validation.parent.cycle");
            verify(menuItemRepository, never()).save(any(MenuItem.class));
        }
    }

    @BeforeEach
    void setUp() {
        menuItemRepository = mock(MenuItemRepository.class);
        processRepository = mock(MenuItemProcessRepository.class);
        docTypeRepository = mock(DocTypeRepository.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any(), any())).thenAnswer(inv -> inv.getArgument(0));

        MenuItemMapper mapper = Mappers.getMapper(MenuItemMapper.class);
        service = new MenuItemServiceImpl(menuItemRepository, processRepository, docTypeRepository, mapper, messageHelper);
    }

    @Nested
    @DisplayName("Thêm mới mục menu (create)")
    class CreateTests {

        @Test
        @DisplayName("Thành công: Thêm nhóm gốc (Level 1)")
        void create_rootGroup_success() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NHAP_HANG")
                    .label("Quản lý nhập hàng")
                    .moduleCode("NHAP_HANG")
                    .icon("fa-truck-loading")
                    .sortOrder(1)
                    .status(1)
                    .build();

            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(false);
            when(menuItemRepository.save(any(MenuItem.class))).thenAnswer(inv -> {
                MenuItem m = inv.getArgument(0);
                m.setMenuItemId(1L);
                return m;
            });
            when(menuItemRepository.findById(1L)).thenReturn(Optional.of(
                    MenuItem.builder()
                            .menuItemId(1L)
                            .menuCode("NHAP_HANG")
                            .label("Quản lý nhập hàng")
                            .moduleCode("NHAP_HANG")
                            .sortOrder(1)
                            .status(1)
                            .build()
            ));

            MenuItemDto result = service.create(dto);
            assertThat(result).isNotNull();
            assertThat(result.getCode()).isEqualTo("NHAP_HANG");
            assertThat(result.getParentCode()).isNull();
            verify(processRepository, never()).saveAll(any());
        }

        @Test
        @DisplayName("Thành công: Thêm mục con mở quy trình")
        void create_childWithProcs_success() {
            MenuItemProcessDto p1 = MenuItemProcessDto.builder()
                    .categoryCode("LUONG_THUC")
                    .method("NHAP_DTHAU")
                    .processKey("nh-lt-dau-thau")
                    .label("Nhập lương thực — Đấu thầu")
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_NHAPHANG")
                    .parentCode("NHAP_HANG")
                    .label("Nhập hàng")
                    .moduleCode("NHAP_HANG")
                    .sortOrder(1)
                    .status(1)
                    .procs(List.of(p1))
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_NHAPHANG")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);
            when(menuItemRepository.save(any(MenuItem.class))).thenAnswer(inv -> {
                MenuItem m = inv.getArgument(0);
                m.setMenuItemId(2L);
                return m;
            });
            when(menuItemRepository.findById(2L)).thenReturn(Optional.of(
                    MenuItem.builder()
                            .menuItemId(2L)
                            .menuCode("NH_NHAPHANG")
                            .parentCode("NHAP_HANG")
                            .label("Nhập hàng")
                            .moduleCode("NHAP_HANG")
                            .sortOrder(1)
                            .status(1)
                            .build()
            ));

            MenuItemDto result = service.create(dto);
            assertThat(result).isNotNull();
            verify(processRepository).saveAll(any());
            // ROUTE để trống ⇒ tự điền đường dẫn màn quy trình của CHÍNH mục này
            verify(menuItemRepository).save(argThat(m -> "/document-dynamic/menu/NH_NHAPHANG".equals(m.getRoute())));
        }

        @Test
        @DisplayName("Lỗi: Mục có quy trình mà ROUTE trỏ sang mã menu khác")
        void create_procRouteOfOtherMenu_throwsException() {
            MenuItemProcessDto p1 = MenuItemProcessDto.builder().categoryCode("LT").method("NHAP_DTHAU")
                    .processKey("NHAP_LTM_DTHAU").build();
            MenuItemDto dto = MenuItemDto.builder().code("NH_NHAPHANG").parentCode("NHAP_HANG").label("Nhập hàng")
                    .moduleCode("NHAP_HANG").route("/document-dynamic/menu/XUAT_HANG_QT").procs(List.of(p1)).build();

            when(menuItemRepository.existsByMenuCode("NH_NHAPHANG")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("menuItem.validation.route.processMismatch");
            verify(menuItemRepository, never()).save(any(MenuItem.class));
        }

        @Test
        @DisplayName("Thành công: Thêm mục con mở màn danh sách chứng từ")
        void create_childWithDocType_success() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_TRACUU")
                    .parentCode("NHAP_HANG")
                    .label("Tra cứu phiếu nhập kho")
                    .moduleCode("NHAP_HANG")
                    .docTypeCode("PNK")
                    .sortOrder(2)
                    .status(1)
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_TRACUU")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);
            when(docTypeRepository.findByCode("PNK")).thenReturn(Optional.of(
                    DocType.builder().docTypeId(10L).code("PNK").name("Phiếu nhập kho").build()
            ));
            when(menuItemRepository.save(any(MenuItem.class))).thenAnswer(inv -> {
                MenuItem m = inv.getArgument(0);
                m.setMenuItemId(3L);
                return m;
            });
            when(menuItemRepository.findById(3L)).thenReturn(Optional.of(
                    MenuItem.builder()
                            .menuItemId(3L)
                            .menuCode("NH_TRACUU")
                            .parentCode("NHAP_HANG")
                            .label("Tra cứu phiếu nhập kho")
                            .docTypeCode("PNK")
                            .moduleCode("NHAP_HANG")
                            .sortOrder(2)
                            .status(1)
                            .build()
            ));

            MenuItemDto result = service.create(dto);
            assertThat(result).isNotNull();
            assertThat(result.getDocTypeCode()).isEqualTo("PNK");
            assertThat(result.getDocTypeName()).isEqualTo("Phiếu nhập kho");
        }

        @Test
        @DisplayName("Lỗi: Mã menu bị trùng")
        void create_duplicateCode_throwsException() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NHAP_HANG")
                    .label("Quản lý nhập hàng")
                    .moduleCode("NHAP_HANG")
                    .build();

            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Mã menu có ký tự ngoài [A-Z0-9_-] (ghép vào TYPE AP_DOMAIN + query string)")
        void create_codeWithSpecialChars_throwsException() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NHAP&type=X")
                    .label("Menu lạ")
                    .moduleCode("NHAP_HANG")
                    .build();

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Tự làm cha chính nó")
        void create_selfParent_throwsException() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NHAP_HANG")
                    .parentCode("NHAP_HANG")
                    .label("Quản lý nhập hàng")
                    .moduleCode("NHAP_HANG")
                    .build();

            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(false);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Nhóm cha không tồn tại")
        void create_parentNotFound_throwsException() {
            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_TEST")
                    .parentCode("KHONG_TON_TAI")
                    .label("Test")
                    .moduleCode("NHAP_HANG")
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_TEST")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("KHONG_TON_TAI")).thenReturn(false);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Mục con chọn cả Chứng từ lẫn Quy trình")
        void create_openBoth_throwsException() {
            MenuItemProcessDto p1 = MenuItemProcessDto.builder()
                    .processKey("nh-lt-dau-thau")
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_CONFLICT")
                    .parentCode("NHAP_HANG")
                    .label("Conflict")
                    .moduleCode("NHAP_HANG")
                    .docTypeCode("PNK")
                    .procs(List.of(p1))
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_CONFLICT")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Quy trình thiếu processKey")
        void create_procMissingKey_throwsException() {
            MenuItemProcessDto p1 = MenuItemProcessDto.builder()
                    .categoryCode("LUONG_THUC")
                    .method("NHAP_DTHAU")
                    .processKey("")
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_MISSING")
                    .parentCode("NHAP_HANG")
                    .label("Missing")
                    .moduleCode("NHAP_HANG")
                    .procs(List.of(p1))
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_MISSING")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Trùng tổ hợp loại hàng và hình thức")
        void create_procDuplicateCombo_throwsException() {
            MenuItemProcessDto p1 = MenuItemProcessDto.builder()
                    .categoryCode("LUONG_THUC")
                    .method("NHAP_DTHAU")
                    .processKey("flow-1")
                    .build();
            MenuItemProcessDto p2 = MenuItemProcessDto.builder()
                    .categoryCode("LUONG_THUC")
                    .method("NHAP_DTHAU")
                    .processKey("flow-2")
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .code("NH_DUP")
                    .parentCode("NHAP_HANG")
                    .label("Dup")
                    .moduleCode("NHAP_HANG")
                    .procs(List.of(p1, p2))
                    .build();

            when(menuItemRepository.existsByMenuCode("NH_DUP")).thenReturn(false);
            when(menuItemRepository.existsByMenuCode("NHAP_HANG")).thenReturn(true);

            assertThatThrownBy(() -> service.create(dto))
                    .isInstanceOf(ValidationException.class);
        }
    }

    @Nested
    @DisplayName("Cập nhật mục menu (update)")
    class UpdateTests {

        @Test
        @DisplayName("Lỗi: Đổi mã menu (code immutable)")
        void update_codeImmutable_throwsException() {
            MenuItem existing = MenuItem.builder()
                    .menuItemId(1L)
                    .menuCode("NHAP_HANG")
                    .label("Cũ")
                    .moduleCode("NHAP_HANG")
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .id(1L)
                    .code("NHAP_HANG_MOI")
                    .label("Mới")
                    .moduleCode("NHAP_HANG")
                    .build();

            when(menuItemRepository.findById(1L)).thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Lỗi: Không cho đổi nhóm cha về Hết hiệu lực khi còn mục con Hiệu lực")
        void update_deactivateParentWithActiveChildren_throwsException() {
            MenuItem existing = MenuItem.builder()
                    .menuItemId(1L)
                    .menuCode("NHAP_HANG")
                    .label("Nhóm gốc")
                    .moduleCode("NHAP_HANG")
                    .status(1)
                    .build();

            MenuItemDto dto = MenuItemDto.builder()
                    .id(1L)
                    .code("NHAP_HANG")
                    .label("Nhóm gốc cập nhật")
                    .moduleCode("NHAP_HANG")
                    .status(0)
                    .build();

            when(menuItemRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(menuItemRepository.findActiveChildCodesByParentCode("NHAP_HANG"))
                    .thenReturn(List.of("NH_NHAPHANG", "NH_TRACUU"));

            assertThatThrownBy(() -> service.update(dto))
                    .isInstanceOf(ValidationException.class);
        }
    }

    @Nested
    @DisplayName("Xóa mục menu (delete)")
    class DeleteTests {

        @Test
        @DisplayName("Lỗi: Không cho xóa nhóm gốc còn mục con")
        void delete_hasChildren_throwsException() {
            MenuItem root = MenuItem.builder()
                    .menuItemId(1L)
                    .menuCode("NHAP_HANG")
                    .label("Nhóm gốc")
                    .build();

            when(menuItemRepository.findById(1L)).thenReturn(Optional.of(root));
            when(menuItemRepository.findActiveChildCodesByParentCode("NHAP_HANG"))
                    .thenReturn(List.of("NH_NHAPHANG", "NH_TRACUU"));

            assertThatThrownBy(() -> service.delete(1L))
                    .isInstanceOf(ValidationException.class);
        }

        @Test
        @DisplayName("Thành công: Xóa mục không có mục con")
        void delete_leaf_success() {
            MenuItem leaf = MenuItem.builder()
                    .menuItemId(2L)
                    .menuCode("NH_TRACUU")
                    .parentCode("NHAP_HANG")
                    .label("Mục con")
                    .build();

            when(menuItemRepository.findById(2L)).thenReturn(Optional.of(leaf));
            when(menuItemRepository.findActiveChildCodesByParentCode("NH_TRACUU"))
                    .thenReturn(List.of());

            service.delete(2L);

            // Xoá MỀM: service đặt STATUS=0 rồi lưu lại, không xoá dòng lẫn tổ hợp quy trình của nó.
            assertThat(leaf.getStatus()).isZero();
            verify(menuItemRepository).save(leaf);
            verify(menuItemRepository, never()).delete(any(MenuItem.class));
            verify(processRepository, never()).deleteByMenuCode(anyString());
        }
    }
}
