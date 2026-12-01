package com.business.common.service.impl;

import com.business.common.entity.SyncContract;
import com.business.common.entity.SyncContractGoods;
import com.business.common.entity.SyncContractSite;
import com.business.common.enums.SyncType;
import com.business.common.model.response.SyncContractResponse;
import com.business.common.repository.SyncContractCriteriaRepository;
import com.business.common.repository.SyncContractGoodsRepository;
import com.business.common.repository.SyncContractRepository;
import com.business.common.repository.SyncContractSiteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/** Hợp đồng đồng bộ theo sheet Tích hợp PB8 (03/11): API đọc trả đủ cột mới + điểm kho, CCCD vẫn che. */
@ExtendWith(MockitoExtension.class)
class SyncServiceContractSiteTest {

    @Mock
    private SyncContractRepository contracts;
    @Mock
    private SyncContractGoodsRepository goods;
    @Mock
    private SyncContractCriteriaRepository criteria;
    @Mock
    private SyncContractSiteRepository sites;
    @InjectMocks
    private SyncServiceImpl service;

    private static SyncContract contract(long id) {
        return SyncContract.builder().contractId(id).contractNo("HD-" + id).repIdNo("001203004567")
                .repIdIssueDate(LocalDate.of(2020, 5, 1)).repIdIssuePlace("Cục CSQLHC").receiverOrgName("Công ty A")
                .receiverAddress("Hà Nội").carrierName("Vận tải B").carrierAddress("Hải Phòng").decisionNo("112/QĐ-DTNN")
                .build();
    }

    private static SyncContractSite site(long id, long contractId, long warehouseId) {
        return SyncContractSite.builder().contractSiteId(id).contractId(contractId).seqNo((int) id)
                .warehouseId(warehouseId).siteCode("DK-" + warehouseId).siteName("Điểm kho " + warehouseId).build();
    }

    @Test
    void getById_returnsNewColumnsAndSites_masksIdNo() {
        when(contracts.findById(1L)).thenReturn(Optional.of(contract(1)));
        when(goods.findByContractId(1L)).thenReturn(List.of(
                SyncContractGoods.builder().contractGoodsId(5L).contractId(1L).quantity(BigDecimal.TEN)
                        .requestedQty(new BigDecimal("12.5")).build()));
        when(criteria.findByContractId(1L)).thenReturn(List.of());
        when(sites.findByContractIdOrderBySeqNoAscContractSiteIdAsc(1L)).thenReturn(List.of(site(1, 1, 9), site(2, 1, 10)));

        SyncContractResponse r = (SyncContractResponse) service.getById(SyncType.CONTRACT, 1L);

        assertThat(r.getContract().getRepIdNo()).isNotEqualTo("001203004567").contains("*");
        assertThat(r.getContract().getRepIdIssueDate()).isEqualTo(LocalDate.of(2020, 5, 1));
        assertThat(r.getContract().getRepIdIssuePlace()).isEqualTo("Cục CSQLHC");
        assertThat(r.getContract().getReceiverOrgName()).isEqualTo("Công ty A");
        assertThat(r.getContract().getReceiverAddress()).isEqualTo("Hà Nội");
        assertThat(r.getContract().getCarrierName()).isEqualTo("Vận tải B");
        assertThat(r.getContract().getCarrierAddress()).isEqualTo("Hải Phòng");
        assertThat(r.getContract().getDecisionNo()).isEqualTo("112/QĐ-DTNN");
        assertThat(r.getGoods().get(0).getRequestedQty()).isEqualByComparingTo("12.5");
        assertThat(r.getSites()).extracting("warehouseId").containsExactly(9L, 10L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getAll_groupsSitesByContract() {
        when(contracts.findAll()).thenReturn(List.of(contract(1), contract(2)));
        when(goods.findByContractIdInOrderByContractIdAscSeqNoAscContractGoodsIdAsc(anyCollection())).thenReturn(List.of());
        when(criteria.findByContractIdInOrderByContractIdAscSeqNoAscContractCriteriaIdAsc(anyCollection())).thenReturn(List.of());
        when(sites.findByContractIdInOrderByContractIdAscSeqNoAscContractSiteIdAsc(anyCollection()))
                .thenReturn(List.of(site(1, 1, 9), site(2, 2, 13), site(3, 2, 14)));

        List<Object> all = service.getAll(SyncType.CONTRACT);

        assertThat(all).hasSize(2);
        SyncContractResponse first = (SyncContractResponse) all.get(0);
        SyncContractResponse second = (SyncContractResponse) all.get(1);
        assertThat(first.getSites()).extracting("warehouseId").containsExactly(9L);
        assertThat(second.getSites()).extracting("warehouseId").containsExactly(13L, 14L);
    }
}
