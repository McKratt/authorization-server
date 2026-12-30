package net.bakaar.authz.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.bakaar.authz.domain.NameConflictException;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UserAccess;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.UserSummary;
import net.bakaar.authz.domain.Username;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class UserPersistenceAdapterIT {

    private StoreFixture fixture;
    private UserId alice;
    private UserId bob;
    private RoleId crmAdmin;
    private RoleId crmViewer;
    private RoleId billingViewer;

    @BeforeEach
    void setUp() {
        fixture = new StoreFixture();
        alice = new UserId(fixture.database.idOf("app_user", "alice"));
        bob = new UserId(fixture.database.idOf("app_user", "bob"));
        crmAdmin = new RoleId(fixture.database.idOf("role", "crm/admin"));
        crmViewer = new RoleId(fixture.database.idOf("role", "crm/viewer"));
        billingViewer = new RoleId(fixture.database.idOf("role", "billing/viewer"));
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    @Test
    void should_group_roles_by_application_when_finding_all_users() {
        List<UserAccess> all = fixture.transactions.inTransaction(fixture.users::findAll);

        assertThat(all).extracting(u -> u.username().value()).startsWith("alice", "bob");
        assertThat(describe(all.get(0))).containsExactly("billing:[admin, viewer]", "crm:[viewer]");
        assertThat(describe(all.get(1))).containsExactly("crm:[admin]");
    }

    @Test
    void should_return_one_user_or_empty_when_finding_by_id() {
        Optional<UserAccess> found = fixture.transactions.inTransaction(() -> fixture.users.find(alice));
        Optional<UserAccess> missing = fixture.transactions.inTransaction(() -> fixture.users.find(UserId.next()));

        assertThat(found).get().extracting(u -> u.username().value()).isEqualTo("alice");
        assertThat(missing).isEmpty();
    }

    @Test
    void should_throw_name_conflict_when_the_username_is_duplicated() {
        assertThatThrownBy(() -> fixture.transactions.run(
                () -> fixture.users.insert(UserId.next(), new Username("alice"))))
                .isInstanceOfSatisfying(NameConflictException.class, e -> assertThat(e.field()).isEqualTo("username"));
    }

    @Test
    void should_roll_back_when_the_work_throws() {
        UserId id = UserId.next();

        assertThatThrownBy(() -> fixture.transactions.run(() -> {
            fixture.users.insert(id, new Username("ghost"));
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(id))).isEmpty();
    }

    @Test
    void should_join_the_outer_transaction_when_transactions_are_nested() {
        UserId id = UserId.next();

        assertThatThrownBy(() -> fixture.transactions.run(() -> {
            fixture.transactions.run(() -> fixture.users.insert(id, new Username("nested")));
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(id))).isEmpty();
    }

    @Test
    void should_refuse_the_current_connection_when_outside_a_transaction() {
        assertThatThrownBy(fixture.transactions::current).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void should_rename_and_delete_the_user_when_the_user_exists() {
        UserId id = UserId.next();
        fixture.transactions.run(() -> fixture.users.insert(id, new Username("temp")));

        boolean renamed = fixture.transactions.inTransaction(() -> fixture.users.rename(id, new Username("temp2")));
        boolean deleted = fixture.transactions.inTransaction(() -> fixture.users.delete(id));
        boolean deletedAgain = fixture.transactions.inTransaction(() -> fixture.users.delete(id));

        assertThat(renamed).isTrue();
        assertThat(deleted).isTrue();
        assertThat(deletedAgain).isFalse();
    }

    @Test
    void should_find_users_losing_all_roles_when_deleting_crm_admin() {
        List<UserSummary> losing = fixture.transactions.inTransaction(
                () -> fixture.users.usersLosingAllRoles(Set.of(crmAdmin), Optional.empty()));

        assertThat(losing).extracting(u -> u.username().value()).containsExactly("bob");
    }

    @Test
    void should_find_users_losing_all_roles_when_limited_to_one_user() {
        assertThat(fixture.transactions.inTransaction(
                () -> fixture.users.usersLosingAllRoles(Set.of(crmViewer), Optional.of(alice)))).isEmpty();
        assertThat(fixture.transactions.inTransaction(
                () -> fixture.users.usersLosingAllRoles(Set.of(crmAdmin), Optional.of(bob))))
                .extracting(u -> u.username().value()).containsExactly("bob");
    }

    @Test
    void should_keep_the_user_when_a_role_is_granted_back_before_the_deletion() {
        fixture.transactions.run(() -> fixture.users.revoke(bob, crmAdmin));
        fixture.transactions.run(() -> fixture.users.grant(bob, Set.of(billingViewer)));

        List<UserSummary> deleted = fixture.transactions.inTransaction(
                () -> fixture.users.deleteUsersWithoutRoles(List.of(bob)));

        assertThat(deleted).isEmpty();
        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(bob))).isPresent();
    }

    @Test
    @Timeout(60)
    void should_keep_the_user_when_a_grant_races_the_deletion_of_roleless_users() throws Exception {
        try (Connection grantor = DriverManager.getConnection(
                fixture.database.jdbcUrl(), fixture.database.username(), fixture.database.password())) {
            grantor.setAutoCommit(false);
            try (PreparedStatement insert = grantor.prepareStatement(
                    "INSERT INTO user_role (user_id, role_id) VALUES (?, ?)")) {
                insert.setLong(1, bob.value());
                insert.setLong(2, billingViewer.value());
                insert.executeUpdate();
            }
            // grantor now holds a key-share lock on bob's row, uncommitted

            CompletableFuture<List<UserSummary>> deletion = CompletableFuture.supplyAsync(
                    () -> fixture.transactions.inTransaction(() -> {
                        fixture.users.revoke(bob, crmAdmin);
                        return fixture.users.deleteUsersWithoutRoles(List.of(bob));
                    }));

            awaitBlockedOnLock();
            assertThat(deletion).isNotDone();
            grantor.commit();

            assertThat(deletion.get(30, TimeUnit.SECONDS)).isEmpty();
        }
        var bobAccess = fixture.transactions.inTransaction(() -> fixture.users.find(bob));
        assertThat(bobAccess).isPresent();
        assertThat(bobAccess.get().applications()).extracting(a -> a.name().value()).containsExactly("billing");
    }

    private void awaitBlockedOnLock() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        try (Connection monitor = DriverManager.getConnection(
                fixture.database.jdbcUrl(), fixture.database.username(), fixture.database.password());
             PreparedStatement query = monitor.prepareStatement(
                     "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()")) {
            while (System.nanoTime() < deadline) {
                try (ResultSet rs = query.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        return;
                    }
                }
                Thread.sleep(50);
            }
        }
        throw new AssertionError("deletion never blocked on the concurrent grant");
    }

    @Test
    void should_delete_users_when_they_have_no_roles() {
        fixture.transactions.run(() -> fixture.users.revoke(bob, crmAdmin));

        List<UserSummary> deleted = fixture.transactions.inTransaction(
                () -> fixture.users.deleteUsersWithoutRoles(List.of(alice, bob)));

        assertThat(deleted).extracting(UserSummary::id).containsExactly(bob);
        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(bob))).isEmpty();
        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(alice))).isPresent();
    }

    @Test
    void should_be_idempotent_when_granting_and_report_the_change_when_revoking() {
        fixture.transactions.run(() -> fixture.users.grant(bob, Set.of(crmAdmin, crmViewer)));

        assertThat(fixture.transactions.inTransaction(() -> fixture.users.find(bob)).orElseThrow()
                .applications().get(0).roles()).hasSize(2);
        assertThat(fixture.transactions.inTransaction(() -> fixture.users.revoke(bob, crmViewer))).isTrue();
        assertThat(fixture.transactions.inTransaction(() -> fixture.users.revoke(bob, crmViewer))).isFalse();
    }

    private static List<String> describe(UserAccess user) {
        return user.applications().stream()
                .map(a -> a.name().value() + ":" + a.roles().stream().map(r -> r.name().value()).toList())
                .toList();
    }
}
