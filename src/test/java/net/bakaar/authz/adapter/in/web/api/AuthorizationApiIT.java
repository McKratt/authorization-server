package net.bakaar.authz.adapter.in.web.api;

import static io.restassured.RestAssured.given;
import static net.bakaar.authz.support.TestIdentityProvider.AUDIENCE;
import static net.bakaar.authz.support.TestIdentityProvider.ISSUER;
import static net.bakaar.authz.support.TestIdentityProvider.validClaims;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

import io.helidon.config.Config;
import io.helidon.config.ConfigSources;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import net.bakaar.authz.configuration.AuthorizationServerConfiguration;
import net.bakaar.authz.support.TestDatabase;
import net.bakaar.authz.support.TestIdentityProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * End to end: real server, real PostgreSQL, WireMock as identity provider.
 */
class AuthorizationApiIT {

    private static TestDatabase database;
    private static TestIdentityProvider idp;
    private static AuthorizationServerConfiguration.RunningServer server;

    @BeforeAll
    static void setUp() {
        database = new TestDatabase();
        idp = new TestIdentityProvider();
        server = AuthorizationServerConfiguration.start(Config.just(ConfigSources.create(Map.of(
                "server.port", "0",
                "db.url", database.jdbcUrl(),
                "db.username", database.username(),
                "db.password", database.password(),
                "jwt.issuer", ISSUER,
                "jwt.jwks-uri", idp.jwksUri(),
                "jwt.audiences", AUDIENCE,
                "jwt.allow-insecure-jwks-uri", "true"))));
        database.insertFixtures();
    }

    @AfterAll
    static void tearDown() {
        server.close();
        idp.close();
        database.close();
    }

    @Test
    void should_return_the_roles_of_the_token_owner_for_the_application() {
        api(idp.tokenFor("alice"))
                .queryParam("application", "billing")
                .when().get()
                .then().statusCode(200)
                .contentType(ContentType.JSON)
                .header("Cache-Control", "no-store")
                .body("username", equalTo("alice"))
                .body("application", equalTo("billing"))
                .body("roles", contains("admin", "viewer"));
    }

    @Test
    void should_return_only_the_requested_application_roles() {
        api(idp.tokenFor("alice"))
                .queryParam("application", "crm")
                .when().get()
                .then().statusCode(200)
                .body("roles", contains("viewer"));
    }

    @Test
    void should_ignore_any_attempt_to_name_another_user() {
        api(idp.tokenFor("alice"))
                .queryParam("application", "crm")
                .queryParam("username", "bob")
                .queryParam("user", "bob")
                .header("X-Forwarded-User", "bob")
                .when().get()
                .then().statusCode(200)
                .body("username", equalTo("alice"))
                .body("roles", contains("viewer"));
    }

    @Test
    void should_return_404_when_the_user_has_no_role_for_the_application() {
        api(idp.tokenFor("bob"))
                .queryParam("application", "billing")
                .when().get()
                .then().statusCode(404)
                .body("error", equalTo("not_found"))
                .body("$", not(hasKey("roles")));
    }

    @Test
    void should_return_the_same_404_when_application_or_user_is_unknown() {
        api(idp.tokenFor("alice")).queryParam("application", "unknown")
                .when().get().then().statusCode(404).body("error", equalTo("not_found"));
        api(idp.tokenFor("mallory")).queryParam("application", "billing")
                .when().get().then().statusCode(404).body("error", equalTo("not_found"));
    }

    @Test
    void should_return_401_when_the_token_is_missing() {
        given().port(server.port()).basePath("/api/v1/authorizations")
                .queryParam("application", "billing")
                .when().get()
                .then().statusCode(401)
                .header("WWW-Authenticate", "Bearer")
                .body("$", not(hasKey("roles")));
    }

    @Test
    void should_return_401_when_the_scheme_is_not_bearer() {
        given().port(server.port()).basePath("/api/v1/authorizations")
                .header("Authorization", "Basic YWxpY2U6c2VjcmV0")
                .queryParam("application", "billing")
                .when().get()
                .then().statusCode(401);
    }

    @Test
    void should_return_401_when_there_are_two_authorization_headers() {
        given().port(server.port()).basePath("/api/v1/authorizations")
                .header("Authorization", "Bearer " + idp.tokenFor("bob"))
                .header("Authorization", "Bearer " + idp.tokenFor("alice"))
                .queryParam("application", "billing")
                .when().get()
                .then().statusCode(401);
    }

    @Test
    void should_return_401_when_the_token_is_untrusted() {
        RequestSpecification forged = api(TestIdentityProvider.sign(validClaims("alice").build(),
                TestIdentityProvider.generateKey(TestIdentityProvider.KEY_ID)));
        forged.queryParam("application", "billing")
                .when().get()
                .then().statusCode(401)
                .header("WWW-Authenticate", "Bearer error=\"invalid_token\"")
                .body("error", equalTo("invalid_token"));
    }

    @Test
    void should_return_401_when_the_token_is_expired() {
        String expired = idp.sign(validClaims("alice")
                .expirationTime(Date.from(Instant.now().minusSeconds(120))).build());
        api(expired).queryParam("application", "billing")
                .when().get().then().statusCode(401);
    }

    @Test
    void should_return_401_before_validating_the_application_parameter() {
        given().port(server.port()).basePath("/api/v1/authorizations")
                .when().get()
                .then().statusCode(401);
    }

    @Test
    void should_return_400_when_the_application_is_missing() {
        api(idp.tokenFor("alice")).when().get().then().statusCode(400).body("error", equalTo("invalid_request"));
    }

    @Test
    void should_return_400_when_the_application_is_repeated() {
        api(idp.tokenFor("alice"))
                .queryParam("application", "crm", "billing")
                .when().get()
                .then().statusCode(400);
    }

    @Test
    void should_return_400_when_the_application_name_is_invalid() {
        api(idp.tokenFor("alice")).queryParam("application", "billing' OR '1'='1")
                .when().get().then().statusCode(400);
        api(idp.tokenFor("alice")).queryParam("application", "%")
                .when().get().then().statusCode(400);
    }

    @Test
    void should_report_up_when_calling_the_health_endpoint() {
        given().port(server.port()).when().get("/observe/health").then().statusCode(204);
    }

    private static RequestSpecification api(String token) {
        return given().port(server.port())
                .basePath("/api/v1/authorizations")
                .header("Authorization", "Bearer " + token);
    }
}
