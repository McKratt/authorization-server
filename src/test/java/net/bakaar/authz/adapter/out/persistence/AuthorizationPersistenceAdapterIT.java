package net.bakaar.authz.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import io.helidon.config.Config;
import io.helidon.config.ConfigSources;
import java.util.Map;
import net.bakaar.authz.domain.ApplicationName;
import net.bakaar.authz.domain.Role;
import net.bakaar.authz.domain.Username;
import net.bakaar.authz.support.TestDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AuthorizationPersistenceAdapterIT {

    private static TestDatabase database;
    private static HikariDataSource dataSource;
    private static AuthorizationPersistenceAdapter adapter;

    @BeforeAll
    static void setUp() {
        database = new TestDatabase();
        Config db = Config.just(ConfigSources.create(Map.of(
                "url", database.jdbcUrl(),
                "username", database.username(),
                "password", database.password())));
        dataSource = Database.dataSource(db);
        Database.migrate(dataSource);
        database.insertFixtures();
        adapter = new AuthorizationPersistenceAdapter(dataSource);
    }

    @AfterAll
    static void tearDown() {
        dataSource.close();
        database.close();
    }

    @Test
    void should_return_only_the_roles_of_the_requested_application() {
        assertThat(adapter.loadRoles(new Username("alice"), new ApplicationName("billing")))
                .containsExactly(new Role("admin"), new Role("viewer"));
    }

    @Test
    void should_not_return_roles_of_another_user_on_the_same_application() {
        assertThat(adapter.loadRoles(new Username("alice"), new ApplicationName("crm")))
                .containsExactly(new Role("viewer"));
    }

    @Test
    void should_return_empty_when_the_user_has_no_grant_on_the_application() {
        assertThat(adapter.loadRoles(new Username("bob"), new ApplicationName("billing"))).isEmpty();
    }

    @Test
    void should_return_empty_when_the_user_is_unknown() {
        assertThat(adapter.loadRoles(new Username("mallory"), new ApplicationName("billing"))).isEmpty();
    }

    @Test
    void should_return_empty_when_the_application_is_unknown() {
        assertThat(adapter.loadRoles(new Username("alice"), new ApplicationName("unknown"))).isEmpty();
    }

    @Test
    void should_match_the_username_exactly() {
        assertThat(adapter.loadRoles(new Username("ALICE"), new ApplicationName("billing"))).isEmpty();
        assertThat(adapter.loadRoles(new Username("alice%"), new ApplicationName("billing"))).isEmpty();
    }
}
