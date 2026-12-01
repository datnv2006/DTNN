package com.business.common.service.impl;

import com.business.common.dto.ApDomainDto;
import com.business.common.entity.ApDomain;
import com.business.common.model.mapper.ApDomainMapper;
import com.business.common.repository.ApDomainRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.cache.annotation.AnnotationCacheOperationSource;
import org.springframework.cache.interceptor.CacheInterceptor;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApDomainServiceCacheTest {

    @Test
    void cachesActiveAndInactiveValuesSeparatelyForTheSameType() {
        ApDomainRepository repository = mock(ApDomainRepository.class);
        ApDomainMapper mapper = mock(ApDomainMapper.class);
        ApDomainServiceImpl service = new ApDomainServiceImpl(mock(MessageHelper.class), mapper);
        ReflectionTestUtils.setField(service, "repo", repository);

        ApDomain active = ApDomain.builder().type("DOTNHAP").code("B1").name("Đợt đang hiệu lực").status(1).build();
        ApDomain inactive = ApDomain.builder().type("DOTNHAP").code("B0").name("Đợt đã ngừng").status(0).build();
        ApDomainDto activeDto = ApDomainDto.builder().type("DOTNHAP").code("B1").name("Đợt đang hiệu lực").status(1).build();
        ApDomainDto inactiveDto = ApDomainDto.builder().type("DOTNHAP").code("B0").name("Đợt đã ngừng").status(0).build();
        when(repository.findByTypeActive("DOTNHAP")).thenReturn(List.of(active));
        when(repository.findByTypeAndStatusOrderByCodeAsc("DOTNHAP", 0)).thenReturn(List.of(inactive));
        when(mapper.toApDomainDtos(List.of(active))).thenReturn(List.of(activeDto));
        when(mapper.toApDomainDtos(List.of(inactive))).thenReturn(List.of(inactiveDto));

        CacheInterceptor cacheInterceptor = new CacheInterceptor();
        cacheInterceptor.setCacheManager(new ConcurrentMapCacheManager("apDomains"));
        cacheInterceptor.setCacheOperationSource(new AnnotationCacheOperationSource());
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(service);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice(cacheInterceptor);
        ApDomainServiceImpl cachedService = proxyFactory.getProxy();

        assertThat(cachedService.getActiveApDomainsByType("DOTNHAP")).containsExactly(activeDto);
        assertThat(cachedService.getApDomainsByTypeAndStatus("DOTNHAP", 0)).containsExactly(inactiveDto);

        verify(repository).findByTypeActive("DOTNHAP");
        verify(repository).findByTypeAndStatusOrderByCodeAsc("DOTNHAP", 0);
    }
}
