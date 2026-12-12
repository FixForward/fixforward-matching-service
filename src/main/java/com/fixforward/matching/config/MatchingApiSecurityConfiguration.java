package com.fixforward.matching.config;

import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/** Validates Identity user access tokens and restricts provider/customer APIs by role. */
@Configuration(proxyBeanMethods = false)
@Order(2)
public class MatchingApiSecurityConfiguration {

    @Bean
    JwtDecoder matchingApiJwtDecoder(
            @Value("${JWT_SECRET}") String encodedSecret,
            @Value("${IDENTITY_JWKS_URI:http://localhost:8080/oauth2/jwks}") String jwksUri,
            @Value("${IDENTITY_ISSUER:http://localhost:8080}") String issuer,
            @Value("${IDENTITY_USER_AUDIENCE:fixforward-api}") String userAudience) {
        byte[] keyBytes = Base64.getDecoder().decode(encodedSecret);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must decode to at least 32 bytes");
        }
        SecretKey key = new SecretKeySpec(keyBytes, "HmacSHA256");
        JwtDecoder hs256Decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256).build();
        NimbusJwtDecoder rs256Decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256).build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience() != null && jwt.getAudience().contains(userAudience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                                OAuth2ErrorCodes.INVALID_TOKEN, "Identity user token audience is not accepted", null));
        rs256Decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));

        return token -> {
            try {
                String algorithm = SignedJWT.parse(token).getHeader().getAlgorithm().getName();
                return switch (algorithm) {
                    case "HS256" -> hs256Decoder.decode(token);
                    case "RS256" -> rs256Decoder.decode(token);
                    default -> throw new JwtException("Unsupported JWT signing algorithm");
                };
            } catch (java.text.ParseException exception) {
                throw new JwtException("Invalid JWT compact serialization", exception);
            }
        };
    }

    @Bean
    @Order(2)
    SecurityFilterChain matchingApiSecurityFilterChain(
            HttpSecurity http, @Qualifier("matchingApiJwtDecoder") JwtDecoder decoder) throws Exception {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(authorities);

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/provider/matching/**")
                            .hasRole("PROVIDER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/matching/repair-requests/**")
                            .hasRole("CUSTOMER")
                        .requestMatchers("/internal/v1/**").denyAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(authentication)));
        return http.build();
    }
}
