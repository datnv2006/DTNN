package com.fis.inventory.service.impl;

import com.business.common.service.support.EquipmentGoodsCategories;
import com.fis.approval.resolve.RoleScopeDao;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.LotCardDto;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.request.LotCardFilterRequest;
import com.fis.inventory.model.request.LotCardPrintRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.LotCardDetailRepository;
import com.fis.inventory.repository.LotCardRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Thẻ lô hàng (the-lo-hang.md §Phạm vi thẻ, vòng 11 Q2/Q3/Q5) — chạy đúng native SQL production trên H2 chế độ Oracle. Bảng
 * {@code V_NH_WAREHOUSE} ở đây đóng vai kết quả luật phân quyền dữ liệu (chỉ chứa kho người xem được xem).
 */
class LotCardTest {

    private static final long LT = 1L;
    private static final long VT = 3L;

    private static SessionFactory factory;
    private EntityManager em;
    private LotCardServiceImpl service;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url", "jdbc:h2:mem:lot_card;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
        config.setProperty("hibernate.connection.username", "sa");
        factory = config.buildSessionFactory();
    }

    @AfterAll
    static void closeDatabase() {
        if (factory != null) {
            factory.close();
        }
    }

    @AfterEach
    void close() {
        if (em != null) {
            em.getTransaction().rollback();
            em.close();
        }
    }

    @BeforeEach
    void seed() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        LotCardFixture.schema(this::sql);
        LotCardFixture.data(this::sql);
        Map<Long, Warehouse> nodes = LotCardFixture.nodes();
        WarehouseTreeHelper tree = mock(WarehouseTreeHelper.class);
        when(tree.ancestorsOf(any())).thenReturn(nodes);
        when(tree.nodesUnder(2L)).thenReturn(Set.of(2L, 3L, 4L, 5L));
        when(tree.nodesUnder(7L)).thenReturn(Set.of(7L));
        LotCardSettings settings = mock(LotCardSettings.class);
        when(settings.fullStockDocTypes()).thenReturn(List.of("BBNDK_CL"));
        when(settings.receiptDocTypes()).thenReturn(List.of("PNK"));
        when(settings.keeperSignRole()).thenReturn("KEEPER");
        when(settings.storageMethodAttribute()).thenReturn("TT-PPBQ");
        when(settings.keeperSources()).thenReturn(List.of(
                new LotCardSettings.KeeperSource("BBNTBQ", null, "KEEPER_NAME"),
                new LotCardSettings.KeeperSource("BBBGK", "RECEIVER_MEMBERS", "MEMBER_NAME")));
        RoleScopeDao roles = mock(RoleScopeDao.class);
        // Điểm kho 2 có 2 thủ kho (lấy người ghi trên biên bản), điểm kho 8 có 1 thủ kho
        when(roles.resolve(eq(2L), isNull(), eq("KEEPER")))
                .thenReturn(new RoleScopeDao.Resolution("KEEPER@SITE:2", List.of("thu1", "thu2")));
        when(roles.resolve(eq(8L), isNull(), eq("KEEPER")))
                .thenReturn(new RoleScopeDao.Resolution("KEEPER@SITE:8", List.of("thu3")));
        LotCardDetailRepository detail = new LotCardDetailRepository(em);
        LotCardAssembler assembler = new LotCardAssembler(detail, tree,
                new LotCardKeeperResolver(detail, roles, settings), new LotCardQrRenderer(), settings);
        GoodsCategoryRepository categories = mock(GoodsCategoryRepository.class);
        when(categories.findById(LT)).thenReturn(Optional.of(category(LT, "LT")));
        when(categories.findById(VT)).thenReturn(Optional.of(category(VT, "VT-CHCN")));
        EquipmentGoodsCategories equipment = mock(EquipmentGoodsCategories.class);
        when(equipment.isEquipment("VT-CHCN")).thenReturn(true);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        service = new LotCardServiceImpl(new LotCardRepository(em), assembler, settings, categories, equipment, tree, messages);
    }

    @Test
    void foodCardIsOnePerApprovedFullStockRecordWithItsOwnDatesBagsAndQty() {
        List<LotCardDto> cards = search(filter(LT, null, null, null));
        // 9001 (Từ chối), 9003 (Muối), 9005 (kho ngoài phạm vi) không hiện; 9002 + 9004: cùng lô, 2 QĐ ⇒ 2 thẻ
        assertThat(cards).extracting(LotCardDto::getKey).containsExactly("B-9004", "B-9002");
        LotCardDto card = cards.get(1);
        assertThat(card.getDecisionNo()).isEqualTo("QD-01");
        assertThat(card.getSourceDocNo()).isEqualTo("BBNDK-02");
        assertThat(card.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(card.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(card.getQty()).isEqualByComparingTo("150");
        assertThat(card.getBagQty()).isEqualByComparingTo("3000");
        assertThat(card.getLedgerQty()).as("sổ kho lô × QĐ").isEqualByComparingTo("150");
        assertThat(card.getGoodsName()).isEqualTo("Gạo tẻ");
        assertThat(card.getGoodsSpec()).isEqualTo("Gạo tẻ hạt dài 5% tấm");
        assertThat(card.getStorageMethod()).isEqualTo("Bảo quản kín, nạp khí Nitơ (N₂)");
        assertThat(card.getSiteName()).isEqualTo("Điểm kho Phúc Lý");
        assertThat(card.getBuildingName()).isEqualTo("Nhà kho A1");
        assertThat(card.getCompartmentName()).isEqualTo("Ngăn A1/1");
        assertThat(card.getLotName()).isEqualTo("Lô 1");
        assertThat(card.getKeeperName()).as("2 thủ kho ⇒ người ghi trên BB nghiệm thu bảo quản").isEqualTo("Phạm Văn Thủ");
        assertThat(card.getQrImage()).as("danh sách không kèm ảnh QR").isNull();
    }

    @Test
    void filtersByStartDateRangeInclusiveAndByWarehouseSubtree() {
        assertThat(search(filter(LT, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1), null)))
                .extracting(LotCardDto::getKey).containsExactly("B-9002");
        assertThat(search(filter(LT, LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 3), null)))
                .extracting(LotCardDto::getKey).containsExactly("B-9004");
        assertThat(search(filter(LT, null, null, 2L))).hasSize(2);
        assertThat(service.search(request(filter(LT, null, null, null), 1, 1)).getTotalElements())
                .as("tổng lấy từ COUNT(*) OVER () của trang").isEqualTo(2);
        assertThat(service.search(request(filter(LT, null, null, null), 3, 1)).getTotalElements())
                .as("trang vượt cuối: đếm riêng").isEqualTo(2);
        assertThat(search(filter(LT, null, null, 7L))).as("nút kho khác").isEmpty();
    }

    @Test
    void equipmentCardGroupsApprovedReceiptsOfSameLotAndDecisionWithSerials() {
        List<LotCardDto> cards = search(filter(VT, null, null, null));
        assertThat(cards).extracting(LotCardDto::getKey).containsExactly("V-6-501-30");
        LotCardDto card = cards.get(0);
        assertThat(card.isEquipment()).isTrue();
        assertThat(card.getQty()).as("2 PNK Đã duyệt; PNK Từ chối và dòng sổ kho CANCEL bị bỏ").isEqualByComparingTo("3");
        assertThat(card.getStartDate()).isEqualTo(LocalDate.of(2026, 10, 30));
        assertThat(card.getEndDate()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(card.getUom()).isEqualTo("Bộ");
        assertThat(card.getDecisionNo()).isEqualTo("QD-VT");
        assertThat(card.getSerialCount()).isEqualTo(3);
        assertThat(card.getKeeperName()).as("điểm kho 1 thủ kho").isEqualTo("Nguyễn Văn Ba");
    }

    @Test
    void printReturnsCardsInRequestedOrderWithQrAndDropsKeysOutsideScope() {
        LotCardPrintRequest request = new LotCardPrintRequest();
        request.setGoodsCategoryId(LT);
        request.setKeys(List.of("B-9002", "B-9005", "B-9004", "B-9001"));
        List<LotCardDto> cards = service.print(request);
        assertThat(cards).extracting(LotCardDto::getKey).containsExactly("B-9002", "B-9004");
        assertThat(cards).allSatisfy(c -> assertThat(c.getQrImage()).startsWith("data:image/png;base64,"));

        request.setGoodsCategoryId(VT);
        request.setKeys(List.of("V-6-501-30", "V-6-502-30"));
        assertThat(service.print(request)).extracting(LotCardDto::getKey).containsExactly("V-6-501-30");
    }

    @Test
    void rejectsInvalidInputWithoutTouchingSql() {
        assertThatThrownBy(() -> search(filter(null, null, null, null))).isInstanceOf(BadRequestException.class)
                .hasMessage("lotCard.validation.goodsCategory");
        assertThatThrownBy(() -> search(filter(LT, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 1), null)))
                .hasMessage("lotCard.validation.dateRange");
        SearchRequest<LotCardFilterRequest> tooBig = request(filter(LT, null, null, null), 1, 101);
        assertThatThrownBy(() -> service.search(tooBig)).hasMessage("lotCard.validation.paging");
        LotCardPrintRequest print = new LotCardPrintRequest();
        print.setGoodsCategoryId(LT);
        print.setKeys(List.of("B-1 OR 1=1"));
        assertThatThrownBy(() -> service.print(print)).hasMessage("lotCard.validation.printKeys");
        print.setKeys(List.of("V-6-501-30"));
        assertThatThrownBy(() -> service.print(print)).as("khoá Vật tư với loại hàng Lương thực")
                .hasMessage("lotCard.validation.printKeys");
        print.setKeys(java.util.stream.IntStream.rangeClosed(1, 101).mapToObj(i -> "B-" + i).toList());
        assertThatThrownBy(() -> service.print(print)).hasMessage("lotCard.validation.printKeys");
    }

    private List<LotCardDto> search(LotCardFilterRequest filter) {
        return service.search(request(filter, 1, 10)).getContent();
    }

    private static LotCardFilterRequest filter(Long category, LocalDate from, LocalDate to, Long warehouse) {
        LotCardFilterRequest filter = new LotCardFilterRequest();
        filter.setGoodsCategoryId(category);
        filter.setFromDate(from);
        filter.setToDate(to);
        filter.setWarehouseId(warehouse);
        return filter;
    }

    private static SearchRequest<LotCardFilterRequest> request(LotCardFilterRequest filter, int page, int size) {
        SearchRequest<LotCardFilterRequest> request = new SearchRequest<>();
        request.setFilter(filter);
        Pagination pagination = new Pagination();
        pagination.setPage(page);
        pagination.setSize(size);
        request.setPagination(pagination);
        return request;
    }

    private static GoodsCategory category(long id, String code) {
        GoodsCategory category = new GoodsCategory();
        category.setId(id);
        category.setCategoryCode(code);
        return category;
    }

    private void sql(String statement) {
        em.createNativeQuery(statement).executeUpdate();
    }
}
