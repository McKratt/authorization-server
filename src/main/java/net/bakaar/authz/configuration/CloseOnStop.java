package net.bakaar.authz.configuration;

import io.helidon.webserver.http.HttpFeature;
import io.helidon.webserver.http.HttpRouting;
import java.util.logging.Level;
import java.util.logging.Logger;
import lombok.RequiredArgsConstructor;

/**
 * Closes a resource, such as the connection pool, when the web server stops: Helidon calls {@link #afterStop()} once it
 * accepts no more connections and running requests have completed or {@code server.shutdown-grace-period} has elapsed.
 * The server's JVM shutdown hook, on by default, stops it on {@code SIGTERM}.
 */
@RequiredArgsConstructor
final class CloseOnStop implements HttpFeature {

    private static final Logger LOGGER = Logger.getLogger(CloseOnStop.class.getName());

    private final AutoCloseable resource;

    @Override
    public void setup(HttpRouting.Builder routing) {
        // no route: the feature only takes part in the server's lifecycle
    }

    @Override
    public void afterStop() {
        try {
            resource.close();
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to close " + resource, e);
        }
    }
}
