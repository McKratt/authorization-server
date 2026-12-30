package net.bakaar.authz.adapter.out.idp;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static net.bakaar.authz.support.TestIdentityProvider.AUDIENCE;
import static net.bakaar.authz.support.TestIdentityProvider.ISSUER;
import static net.bakaar.authz.support.TestIdentityProvider.KEY_ID;
import static net.bakaar.authz.support.TestIdentityProvider.validClaims;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import io.helidon.config.Config;
import io.helidon.config.ConfigSources;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import net.bakaar.authz.domain.AccessToken;
import net.bakaar.authz.domain.InvalidAccessTokenException;
import net.bakaar.authz.domain.Username;
import net.bakaar.authz.support.TestIdentityProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class JwtAccessTokenVerifierIT {

    private static TestIdentityProvider idp;
    private static TestIdentityProvider attacker;
    private static JwtAccessTokenVerifier verifier;

    @BeforeAll
    static void setUp() {
        idp = new TestIdentityProvider();
        attacker = new TestIdentityProvider();
        verifier = new JwtAccessTokenVerifier(new JwtSettings(
                ISSUER, URI.create(idp.jwksUri()), Set.of(AUDIENCE), "preferred_username",
                Set.of(JWSAlgorithm.RS256), Duration.ofSeconds(30)));
    }

    @AfterAll
    static void tearDown() {
        idp.close();
        attacker.close();
    }

    @Test
    void should_extract_the_username_when_the_token_is_valid() {
        assertThat(verifier.verify(new AccessToken(idp.tokenFor("alice")))).isEqualTo(new Username("alice"));
    }

    @Test
    void should_accept_the_token_when_the_identity_provider_is_slow_to_publish_its_keys() {
        try (var slow = new TestIdentityProvider()) {
            slow.delayJwks(Duration.ofSeconds(1));
            var slowVerifier = new JwtAccessTokenVerifier(new JwtSettings(
                    ISSUER, URI.create(slow.jwksUri()), Set.of(AUDIENCE), "preferred_username",
                    Set.of(JWSAlgorithm.RS256), Duration.ofSeconds(30)));

            assertThat(slowVerifier.verify(new AccessToken(slow.tokenFor("alice"))))
                    .isEqualTo(new Username("alice"));
        }
    }

    @Test
    void should_use_the_configured_username_claim_not_the_subject() {
        String token = idp.sign(validClaims("alice").subject("bob").build());
        assertThat(verifier.verify(new AccessToken(token))).isEqualTo(new Username("alice"));
    }

    @Test
    void should_reject_the_token_when_it_is_expired() {
        Instant past = Instant.now().minusSeconds(120);
        assertRejected(idp.sign(validClaims("alice").expirationTime(Date.from(past)).build()));
    }

    @Test
    void should_reject_the_token_when_it_has_no_expiry() {
        assertRejected(idp.sign(validClaims("alice").expirationTime(null).build()));
    }

    @Test
    void should_reject_the_token_when_it_is_not_yet_valid() {
        Instant future = Instant.now().plusSeconds(120);
        assertRejected(idp.sign(validClaims("alice").notBeforeTime(Date.from(future)).build()));
    }

    @Test
    void should_reject_the_token_when_it_is_from_another_issuer() {
        assertRejected(idp.sign(validClaims("alice").issuer("https://evil.test").build()));
    }

    @Test
    void should_reject_the_token_when_it_has_no_issuer() {
        assertRejected(idp.sign(validClaims("alice").issuer(null).build()));
    }

    @Test
    void should_reject_the_token_when_it_is_for_another_audience() {
        assertRejected(idp.sign(validClaims("alice").audience("another-service").build()));
    }

    @Test
    void should_reject_the_token_when_it_has_no_audience() {
        assertRejected(idp.sign(validClaims("alice").audience((String) null).build()));
    }

    @Test
    void should_reject_the_token_when_it_has_no_username_claim() {
        assertRejected(idp.sign(validClaims("alice").claim("preferred_username", null).build()));
    }

    @Test
    void should_reject_the_token_when_the_username_claim_is_blank() {
        assertRejected(idp.sign(validClaims("alice").claim("preferred_username", " ").build()));
    }

    @Test
    void should_reject_the_token_when_the_username_claim_is_not_a_string() {
        assertRejected(idp.sign(validClaims("alice").claim("preferred_username", 42).build()));
    }

    @Test
    void should_reject_the_token_when_an_unknown_key_reuses_a_trusted_key_id() {
        RSAKey forged = TestIdentityProvider.generateKey(KEY_ID);
        assertRejected(TestIdentityProvider.sign(validClaims("alice").build(), forged));
    }

    @Test
    void should_reject_the_token_when_its_jku_header_points_to_attacker_jwks() throws Exception {
        attacker.wireMock().stubFor(get("/jwks")
                .willReturn(okJson(new JWKSet(attacker.signingKey().toPublicJWK()).toString())));
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(attacker.signingKey().getKeyID())
                .jwkURL(URI.create(attacker.jwksUri()))
                .build();
        assertRejected(TestIdentityProvider.sign(header, validClaims("alice").build(), attacker.signingKey()));
    }

    @Test
    void should_reject_the_token_when_it_embeds_its_own_key() {
        RSAKey forged = TestIdentityProvider.generateKey("embedded");
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(forged.getKeyID())
                .jwk(forged.toPublicJWK())
                .build();
        assertRejected(TestIdentityProvider.sign(header, validClaims("alice").build(), forged));
    }

    @Test
    void should_reject_the_token_when_it_is_unsigned() {
        assertRejected(new PlainJWT(validClaims("alice").build()).serialize());
    }

    @Test
    void should_reject_the_token_when_hmac_signed_with_the_public_key() throws JOSEException {
        byte[] publicKey = idp.signingKey().toPublicJWK().toJSONString().getBytes(StandardCharsets.UTF_8);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(KEY_ID).build(),
                validClaims("alice").build());
        jwt.sign(new MACSigner(publicKey));
        assertRejected(jwt.serialize());
    }

    @Test
    void should_reject_the_token_when_its_payload_was_swapped_to_impersonate_another_user() {
        String[] parts = idp.tokenFor("alice").split("\\.");
        JWTClaimsSet bob = validClaims("bob").build();
        String forged = parts[0] + "." + Base64URL.encode(bob.toString()) + "." + parts[2];
        assertRejected(forged);
    }

    @Test
    void should_reject_when_the_value_is_garbage() {
        assertRejected("not-a-jwt");
    }

    @Test
    void should_reject_settings_when_algorithms_are_symmetric() {
        assertThatIllegalArgumentException().isThrownBy(() -> new JwtSettings(
                ISSUER, URI.create(idp.jwksUri()), Set.of(AUDIENCE), "preferred_username",
                Set.of(JWSAlgorithm.HS256), Duration.ofSeconds(30)));
    }

    @Test
    void should_reject_settings_when_the_audience_is_missing() {
        assertThatIllegalArgumentException().isThrownBy(() -> new JwtSettings(
                ISSUER, URI.create(idp.jwksUri()), Set.of(), "preferred_username",
                Set.of(JWSAlgorithm.RS256), Duration.ofSeconds(30)));
    }

    @Test
    void should_reject_a_plain_http_jwks_uri_by_default() {
        Config config = Config.just(ConfigSources.create(Map.of(
                "issuer", ISSUER,
                "jwks-uri", "http://idp.test/jwks",
                "audiences", AUDIENCE)));
        assertThatIllegalArgumentException().isThrownBy(() -> JwtSettings.fromConfig(config));
    }

    @Test
    void should_parse_comma_separated_audiences_when_reading_settings() {
        Config config = Config.just(ConfigSources.create(Map.of(
                "issuer", ISSUER,
                "jwks-uri", "https://idp.test/jwks",
                "audiences", "a, b")));
        assertThat(JwtSettings.fromConfig(config).audiences()).containsExactlyInAnyOrder("a", "b");
    }

    private static void assertRejected(String token) {
        assertThatThrownBy(() -> verifier.verify(new AccessToken(token)))
                .isInstanceOf(InvalidAccessTokenException.class);
    }
}
