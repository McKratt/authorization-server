package net.bakaar.authz;

import io.helidon.config.Config;
import io.helidon.logging.common.LogConfig;
import io.helidon.service.registry.Services;
import java.util.logging.Logger;
import net.bakaar.authz.configuration.AuthorizationServerConfiguration;
import net.bakaar.authz.configuration.AuthorizationServerConfiguration.RunningServer;

public final class AuthorizationServerApplication {

    private static final Logger LOGGER = Logger.getLogger(AuthorizationServerApplication.class.getName());

    private AuthorizationServerApplication() {
    }

    static void main() {
        LogConfig.configureRuntime();
        // system properties, then environment variables (DB_URL...), then application.yaml
        Config config = Config.create();
        // before any Helidon component is created, so they all read this one
        Services.set(Config.class, config);
        RunningServer server = AuthorizationServerConfiguration.start(config);
        LOGGER.info(() -> "Server started on http://localhost:" + server.port());
    }
}
