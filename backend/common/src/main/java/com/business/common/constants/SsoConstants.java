package com.business.common.constants;

import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PRIVATE;

/**
 * Hằng số của luồng đăng nhập SSO — tên tham số OAuth2/OIDC và đường dẫn endpoint Keycloak.
 *
 * @author system
 */
@NoArgsConstructor(access = PRIVATE)
public final class SsoConstants {

    /** Đường dẫn tương đối so với {@code keycloak.issuer-uri}. */
    @NoArgsConstructor(access = PRIVATE)
    public static final class Path {
        public static final String AUTHORIZE = "/protocol/openid-connect/auth";
        public static final String TOKEN = "/protocol/openid-connect/token";
        public static final String REALMS = "/realms/";
        /** {@code /admin/realms/{realm}/users/{sub}/logout} — cần role realm-management: manage-users. */
        public static final String ADMIN_REALMS = "/admin/realms/";
        public static final String ADMIN_USER_LOGOUT = "/logout";
        public static final String ADMIN_USERS = "/users/";
    }

    /** Tên tham số theo RFC 6749 / RFC 7636 / OIDC Core. */
    @NoArgsConstructor(access = PRIVATE)
    public static final class Param {
        public static final String CLIENT_ID = "client_id";
        public static final String CLIENT_SECRET = "client_secret";
        public static final String RESPONSE_TYPE = "response_type";
        public static final String SCOPE = "scope";
        public static final String STATE = "state";
        public static final String NONCE = "nonce";
        public static final String REDIRECT_URI = "redirect_uri";
        public static final String CODE = "code";
        public static final String CODE_CHALLENGE = "code_challenge";
        public static final String CODE_CHALLENGE_METHOD = "code_challenge_method";
        public static final String CODE_VERIFIER = "code_verifier";
        public static final String GRANT_TYPE = "grant_type";
        public static final String REFRESH_TOKEN = "refresh_token";
    }

    /** Giá trị cố định của các tham số ở trên. */
    @NoArgsConstructor(access = PRIVATE)
    public static final class Value {
        public static final String RESPONSE_TYPE_CODE = "code";
        public static final String GRANT_AUTHORIZATION_CODE = "authorization_code";
        public static final String GRANT_REFRESH_TOKEN = "refresh_token";
        public static final String PKCE_S256 = "S256";
    }

    /** Tên claim đọc từ access token / id_token. */
    @NoArgsConstructor(access = PRIVATE)
    public static final class Claim {
        public static final String PREFERRED_USERNAME = "preferred_username";
        public static final String EMAIL = "email";
        public static final String GIVEN_NAME = "given_name";
        public static final String FAMILY_NAME = "family_name";
        public static final String NAME = "name";
        public static final String FULL_NAME = "fullName";
        public static final String USER_ID = "userId";
        public static final String EMP_ID = "empId";
        public static final String EMPLOYEE_CODE = "employeeCode";
        public static final String POSITION_ID = "positionId";
        public static final String ORG_ID = "orgId";
        public static final String ORG_UNIT_ID = "orgUnitId";
        public static final String WAREHOUSE_ID = "warehouseId";
        public static final String PHONE = "phone";
        public static final String STATUS = "status";
        public static final String NONCE = "nonce";
        public static final String JTI = "jti";
        /** Id phien SSO. Keycloak phat `sid` tu v9; ban cu chi co `session_state`. */
        public static final String SID = "sid";
        public static final String SESSION_STATE = "session_state";
    }

    /** Khoá trong body JSON Keycloak trả về ở endpoint token. */
    @NoArgsConstructor(access = PRIVATE)
    public static final class TokenField {
        public static final String ACCESS_TOKEN = "access_token";
        public static final String EXPIRES_IN = "expires_in";
        public static final String REFRESH_TOKEN = "refresh_token";
        public static final String REFRESH_EXPIRES_IN = "refresh_expires_in";
        public static final String TOKEN_TYPE = "token_type";
        public static final String ID_TOKEN = "id_token";
        public static final String SESSION_STATE = "session_state";
        public static final String SCOPE = "scope";
    }
}
