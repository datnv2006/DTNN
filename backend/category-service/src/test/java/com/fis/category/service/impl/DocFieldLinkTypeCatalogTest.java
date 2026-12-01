package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocFieldLinkTypeCatalogTest {
    @Test void seedsMissingRolesOnceAndPreservesAnExistingInactiveRole() {
        var repo = mock(ApDomainRepository.class);
        Map<String, ApDomain> saved = new HashMap<>();
        var decision = ApDomain.builder().code("DECISION").name("Tên quản trị").status(0).build();
        saved.put("DECISION", decision);
        when(repo.existsByTypeAndCode(eq("LINK_TYPE"), anyString())).thenAnswer(inv -> saved.containsKey(inv.getArgument(1)));
        when(repo.save(any())).thenAnswer(inv -> { ApDomain row = inv.getArgument(0); saved.put(row.getCode(), row); return row; });
        var catalog = new DocFieldLinkTypeCatalog(repo); catalog.run(null); catalog.run(null);
        assertThat(saved).hasSize(11); assertThat(saved.get("DECISION")).isSameAs(decision);
        assertThat(decision.getStatus()).isZero(); verify(repo, times(10)).save(any());
    }
}
