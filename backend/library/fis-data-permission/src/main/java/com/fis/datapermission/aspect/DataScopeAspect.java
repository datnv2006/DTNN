package com.fis.datapermission.aspect;

import com.fis.datapermission.annotation.DataScope;
import com.fis.datapermission.compile.RuleSqlCompiler;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.spi.DataPermissionResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Aspect kích hoạt phân quyền dữ liệu cho method gắn {@link DataScope}.
 * Resolve rule hiệu lực của user hiện tại (qua {@link DataPermissionResolver}) -> biên dịch WHERE
 * -> đặt {@link DataScopeContext}; SQL sinh ra trong method sẽ được StatementInspector chèn điều kiện.
 * Fail-safe: thiếu resolver / lỗi resolve / rule rỗng -> chạy bình thường, KHÔNG chèn (không mở rộng quyền).
 *
 * @author system
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class DataScopeAspect {

    private final ObjectProvider<DataPermissionResolver> resolverProvider;

    @Around("@annotation(dataScope)")
    public Object apply(ProceedingJoinPoint pjp, DataScope dataScope) throws Throwable {
        boolean scopeSet = false;
        DataPermissionResolver resolver = resolverProvider.getIfAvailable();
        if (resolver != null) {
            try {
                List<RuleDefinition> rules = resolver.resolveForCurrentUser(dataScope.entity());
                String where = RuleSqlCompiler.compile(rules);
                if (where != null && !where.isBlank()) {
                    String table = dataScope.table().isBlank() ? dataScope.entity() : dataScope.table();
                    DataScopeContext.set(new DataScopeContext.Scope(table.toUpperCase(), where));
                    scopeSet = true;
                    log.debug("Áp data scope entity={} where=({})", dataScope.entity(), where);
                }
            } catch (Exception e) {
                log.warn("Resolve/compile data scope lỗi (bỏ enforce): {}", e.getMessage());
            }
        }
        try {
            return pjp.proceed();
        } finally {
            if (scopeSet) {
                DataScopeContext.clear();
            }
        }
    }
}
