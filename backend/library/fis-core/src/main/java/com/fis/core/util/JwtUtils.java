package com.fis.core.util;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;

import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JwtUtils {
    
    /**
     * Extract Bearer token from Authorization header.
     * <p>Header format: "Authorization: Bearer &lt;token&gt;" (case-insensitive).</p>
     *
     * @param request current HTTP request
     * @return the raw token string or {@code null} if missing/invalid
     */
    public static String extractBearerToken(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null) {
            return null;
        }
        
        header = header.trim();
        
        // Case-insensitive check for "Bearer "
        String bearer = "Bearer ";
        if (header.length() >= bearer.length() && header.regionMatches(true, 0, bearer, 0, bearer.length())) {
            String token = header.substring(bearer.length()).trim();
            return token.isEmpty() ? null : token;
        }
        
        return null;
    }
    
    /**
     * Extracts the subject ("sub") claim from a JWT token.
     *
     * @param token the JWT token to decode
     * @return the subject claim, or null if the token is invalid or missing the claim
     */
    public static String getSubject(String token) {
        DecodedJWT jwt = decodeJwt(token);
        return Optional.ofNullable(jwt).map(DecodedJWT::getSubject).orElse(null);
    }
    
    /**
     * Extracts all claims from a JWT token.
     *
     * @param token the JWT token to decode
     * @return a map of claims, or null if the token is invalid
     */
    public static Map<String, Claim> getClaims(String token) {
        DecodedJWT jwt = decodeJwt(token);
        return Optional.ofNullable(jwt).map(DecodedJWT::getClaims).orElse(null);
    }
    
    /**
     * Decodes a JWT token without verifying its signature.
     *
     * @param token the JWT token to decode
     * @return the decoded JWT, or null if decoding fails
     */
    public static DecodedJWT decodeJwt(String token) {
        try {
            return JWT.decode(token);
        } catch (JWTDecodeException e) {
            log.error("Invalid token: {}", e.getMessage(), e);
            return null;
        }
    }
    
    /**
     * Verifies a JWT token using the RS256 algorithm with the provided RSA modulus and exponent.
     *
     * @param token    the JWT token to verify
     * @param modulus  the RSA public key modulus (Base64 URL encoded)
     * @param exponent the RSA public key exponent (Base64 URL encoded)
     * @return the DecodedJWT if the token is valid
     * @throws NoSuchAlgorithmException if the RSA key factory is unavailable
     * @throws InvalidKeySpecException  if the modulus/exponent do not form a valid key
     * @throws JWTVerificationException if token verification fails
     */
    public static DecodedJWT verifyTokenWithRSA256(String token, String modulus, String exponent)
            throws NoSuchAlgorithmException, InvalidKeySpecException {
        RSAPublicKey publicKey = getRSAPublicKey(modulus, exponent);
        return verifyTokenWithRSA256(token, publicKey);
    }
    
    /**
     * Verifies a JWT token using RSA256 algorithm and RSAPublicKey.
     *
     * @param token     the JWT token to verify
     * @param publicKey the RSAPublicKey for verification
     * @return DecodedJWT if the token is valid
     * @throws JWTVerificationException if verification fails
     */
    public static DecodedJWT verifyTokenWithRSA256(String token, RSAPublicKey publicKey) {
        Algorithm algorithm = Algorithm.RSA256(publicKey, null);
        JWTVerifier verifier = JWT.require(algorithm).build();
        return verifier.verify(token);
    }
    
    /**
     * Converts modulus and exponent to RSAPublicKey.
     *
     * @param modulus  the modulus as Base64-encoded string
     * @param exponent the exponent as Base64-encoded string
     * @return the RSAPublicKey object
     */
    public static RSAPublicKey getRSAPublicKey(String modulus, String exponent)
            throws NoSuchAlgorithmException, InvalidKeySpecException {
        byte[] modulusBytes = Base64.getUrlDecoder().decode(modulus);
        byte[] exponentBytes = Base64.getUrlDecoder().decode(exponent);
        
        RSAPublicKeySpec spec = new RSAPublicKeySpec(
                new java.math.BigInteger(1, modulusBytes),
                new java.math.BigInteger(1, exponentBytes)
        );
        
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
    }
}
