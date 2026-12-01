package com.fis.category.service;

import com.fis.security.util.SecurityUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.Collection;
import java.util.Arrays;

/** Cùng nguồn mã chức năng với PermissionService ở FE. JWT thiếu claim thì từ chối. */
@Component("warehousePermissionAccess")
public class WarehousePermissionAccess {
    @Value("${backend.security.require-authentication:true}")
    private boolean requireAuthentication;
    @Value("${report.security.function-claim:report_functions}")
    private String functionClaim;

    public boolean view() { return allowed("WAREHOUSE_PERMISSION_VIEW") || manage(); }
    public boolean manage() { return allowed("WAREHOUSE_PERMISSION_UPDATE"); }
    private boolean allowed(String code) {
        if (!requireAuthentication) return true;
        var jwt = SecurityUtils.getJwt();
        if (jwt == null) return false;
        Object claim = jwt.getClaim(functionClaim);
        if (claim instanceof Collection<?> codes) return codes.contains(code);
        return claim instanceof String text && Arrays.asList(text.split("[,\\s]+")).contains(code);
    }
}
