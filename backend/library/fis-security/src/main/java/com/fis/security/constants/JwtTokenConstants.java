package com.fis.security.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JwtTokenConstants {
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Claim {
        /**
         * Subject (unique identifier of the user).
         */
        public static final String SUBJECT = "sub";
        
        /**
         * Preferred username (login username).
         */
        public static final String PREFERRED_USERNAME = "preferred_username";
        
        /**
         * Full name of the user.
         */
        public static final String NAME = "name";
        
        /**
         * User email.
         */
        public static final String EMAIL = "email";
        
        /**
         * Audience claim (which client the token is issued for).
         */
        public static final String AUDIENCE = "aud";
        
        /**
         * Authorized party (client ID).
         */
        public static final String AUTHORIZED_PARTY = "azp";
        
        /**
         * Realm roles container (used by Keycloak).
         */
        public static final String REALM_ACCESS = "realm_access";
        
        /**
         * Client roles container (used by Keycloak).
         */
        public static final String RESOURCE_ACCESS = "resource_access";
        
        /**
         * Roles claim (sometimes mapped from realm or client roles).
         */
        public static final String ROLES = "roles";
        
        /**
         * Token expiration time.
         */
        public static final String EXPIRATION = "exp";
        
        /**
         * Token issued-at time.
         */
        public static final String ISSUED_AT = "iat";
        
        /**
         * Token issuer (Keycloak realm URL).
         */
        public static final String ISSUER = "iss";
        
        /**
         * Token ID.
         */
        public static final String JWT_ID = "jti";
        
        /**
         * Token scope.
         */
        public static final String SCOPE = "scope";
        
        /**
         * Token scope in Azure (short form).
         */
        public static final String SCP = "scp";
        
        /**
         * Client ID.
         */
        public static final String CLIENT_ID = "client_id";
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Header {
        /**
         * Algorithm used to sign the token.
         */
        public static final String ALGORITHM = "alg";
        
        /**
         * Token type (usually "JWT").
         */
        public static final String TYPE = "typ";
        
        /**
         * Content type (optional).
         */
        public static final String CONTENT_TYPE = "cty";
        
        /**
         * Key ID used to sign the token.
         */
        public static final String KEY_ID = "kid";
    }
}
