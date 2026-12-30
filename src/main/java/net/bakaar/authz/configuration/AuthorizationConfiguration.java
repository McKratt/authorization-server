package net.bakaar.authz.configuration;

import io.helidon.config.Config;
import io.helidon.webserver.http.HttpRouting;
import java.util.Optional;
import net.bakaar.authz.adapter.in.web.admin.AuthorizationAdminAdapterConfiguration;
import net.bakaar.authz.adapter.in.web.api.AuthorizationApiAdapterConfiguration;
import net.bakaar.authz.adapter.out.idp.AuthorizationIdpAdapterConfiguration;
import net.bakaar.authz.adapter.out.persistence.AuthorizationPersistenceAdapterConfiguration;
import net.bakaar.authz.application.port.out.AccessTokenVerifier;
import net.bakaar.authz.application.service.ApplicationService;
import net.bakaar.authz.application.service.AuthorizationService;
import net.bakaar.authz.application.service.UserService;

/**
 * Wiring of the authorization context: outgoing adapters, then application services, then incoming adapters.
 * No container. Closing it closes the connection pool.
 */
public final class AuthorizationConfiguration implements AutoCloseable {

    private final AuthorizationPersistenceAdapterConfiguration persistence;
    private final AuthorizationService authorization;
    private final Optional<AuthorizationAdminAdapterConfiguration> admin;
    private final UserService users;
    private final ApplicationService applications;

    /**
     * @throws RuntimeException when a setting is invalid; settings are validated before the pool exists, so a bad
     *                          value cannot leak it
     */
    public AuthorizationConfiguration(Config config) {
        AccessTokenVerifier accessTokenVerifier =
                AuthorizationIdpAdapterConfiguration.accessTokenVerifier(config.get("jwt"));
        admin = AuthorizationAdminAdapterConfiguration.fromConfig(config.get("admin"));
        persistence = new AuthorizationPersistenceAdapterConfiguration(config.get("db"));

        authorization = new AuthorizationService(accessTokenVerifier, persistence.authorizationStore());
        users = new UserService(persistence.transactionRunner(), persistence.userStore(),
                persistence.applicationStore());
        applications = new ApplicationService(persistence.transactionRunner(), persistence.applicationStore(),
                persistence.userStore());
    }

    /** The admin UI is routed only when {@code admin.oidc.issuer} is configured. */
    public void routing(HttpRouting.Builder routing) {
        admin.ifPresent(adminUi -> adminUi.routing(routing, users, applications));
        AuthorizationApiAdapterConfiguration.routing(routing, authorization);
    }

    @Override
    public void close() {
        persistence.close();
    }
}
