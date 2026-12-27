package net.bakaar.authz.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import net.bakaar.authz.application.port.in.DeleteApplicationCommand;
import net.bakaar.authz.application.port.in.DeleteRoleCommand;
import net.bakaar.authz.application.port.in.UpdateRoleCommand;
import net.bakaar.authz.application.port.in.AddRoleCommand;
import io.helidon.config.Config;
import io.helidon.config.ConfigSources;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.bakaar.authz.domain.ApplicationDetails;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.ApplicationName;
import net.bakaar.authz.domain.Description;
import net.bakaar.authz.domain.Email;
import net.bakaar.authz.domain.InvalidInputException;
import net.bakaar.authz.domain.NameConflictException;
import net.bakaar.authz.domain.NewRole;
import net.bakaar.authz.domain.NotFoundException;
import net.bakaar.authz.domain.RoleDetails;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.RoleName;
import net.bakaar.authz.domain.UnconfirmedRemovalException;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.UserSummary;
import net.bakaar.authz.domain.Username;
import net.bakaar.authz.adapter.out.persistence.AuthorizationPersistenceAdapterConfiguration;
import net.bakaar.authz.application.port.in.CreateApplicationCommand;
import net.bakaar.authz.application.port.in.UpdateApplicationCommand;
import net.bakaar.authz.application.port.out.TransactionRunner;
import net.bakaar.authz.application.port.out.UserStore;
import net.bakaar.authz.common.Ids;
import net.bakaar.authz.support.TestDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.Test;

class ApplicationAdminServiceIT {

    private TestDatabase database;
    private AuthorizationPersistenceAdapterConfiguration persistence;
    private TransactionRunner transactions;
    private UserStore users;
    private ApplicationAdminService service;

    @BeforeEach
    void setUp() {
        database = new TestDatabase();
        persistence = new AuthorizationPersistenceAdapterConfiguration(Config.just(ConfigSources.create(Map.of(
                "url", database.jdbcUrl(),
                "username", database.username(),
                "password", database.password()))));
        database.insertFixtures();
        transactions = persistence.transactionRunner();
        users = persistence.userStore();
        service = new ApplicationAdminService(transactions, persistence.applicationStore(), persistence.grantStore(),
                users);
    }

    @AfterEach
    void tearDown() {
        if (persistence != null) {
            persistence.close();
        }
        database.close();
    }

    @Test
    void should_create_the_application_when_roles_are_given() {
        ApplicationId id = service.createApplication(new CreateApplicationCommand(
                new ApplicationName("wiki"), new Email("wiki@bakaar.net"), new Description("Knowledge base"),
                List.of(newRole("editor"), newRole("reader"))));

        ApplicationDetails details = service.getApplication(id);

        assertThat(details.name()).isEqualTo(new ApplicationName("wiki"));
        assertThat(details.responsible()).isEqualTo(new Email("wiki@bakaar.net"));
        assertThat(details.description()).isEqualTo(new Description("Knowledge base"));
        assertThat(details.roles()).extracting(RoleDetails::name, RoleDetails::userCount)
                .containsExactlyInAnyOrder(
                        tuple(new RoleName("editor"), 0),
                        tuple(new RoleName("reader"), 0));
    }

    @Test
    void should_reject_the_creation_when_role_names_are_duplicated() {
        // the command rejects itself, so the use case is never reached
        assertThatThrownBy(() -> service.createApplication(new CreateApplicationCommand(new ApplicationName("wiki"),
                new Email("wiki@bakaar.net"), Description.EMPTY, List.of(newRole("editor"), newRole("editor")))))
                .isInstanceOfSatisfying(InvalidInputException.class, e ->
                        assertThat(e.fieldErrors()).containsEntry("roleName", "Role names must be unique"));
        assertThat(service.listApplications()).extracting(a -> a.name().value())
                .containsExactly("billing", "crm");
    }

    @Test
    void should_report_a_conflict_when_the_application_name_is_duplicated() {
        var command = new CreateApplicationCommand(new ApplicationName("billing"), new Email("x@bakaar.net"),
                Description.EMPTY, List.of());

        assertThatThrownBy(() -> service.createApplication(command))
                .isInstanceOfSatisfying(NameConflictException.class, e -> assertThat(e.field()).isEqualTo("name"));
    }

    @Test
    void should_reject_a_role_deletion_when_orphans_are_not_confirmed() {
        ApplicationId crm = application("crm");
        RoleId crmAdmin = role("crm/admin");

        assertThatThrownBy(() -> service.deleteRole(new DeleteRoleCommand(crm, crmAdmin, Set.of())))
                .isInstanceOfSatisfying(UnconfirmedRemovalException.class, e ->
                        assertThat(e.wouldRemove()).extracting(UserSummary::username)
                                .containsExactly(new Username("bob")));

        assertThat(exists(user("bob"))).isTrue();
        assertThat(service.getApplication(crm).roles()).extracting(RoleDetails::id).contains(crmAdmin);
    }

    @Test
    void should_delete_orphans_when_a_role_deletion_is_confirmed() {
        UserId bob = user("bob");
        service.deleteRole(new DeleteRoleCommand(application("crm"), role("crm/admin"), Set.of(bob)));

        assertThat(exists(bob)).isFalse();
        assertThat(exists(user("alice"))).isTrue();
        assertThat(service.getApplication(application("crm")).roles()).extracting(r -> r.name().value())
                .containsExactly("viewer");
    }

    @Test
    void should_delete_only_users_left_without_roles_when_deleting_an_application() {
        UserId bob = user("bob");
        service.deleteApplication(new DeleteApplicationCommand(application("crm"), Set.of(bob)));

        assertThat(exists(bob)).isFalse();
        assertThat(exists(user("alice"))).isTrue();
        assertThat(service.listApplications()).extracting(a -> a.name().value()).containsExactly("billing");
    }

    @Test
    void should_reject_the_change_when_more_users_than_needed_are_confirmed() {
        ApplicationId crm = application("crm");
        Set<UserId> tooMany = Set.of(user("alice"), user("bob"));

        assertThatThrownBy(() -> service.deleteApplication(new DeleteApplicationCommand(crm, tooMany)))
                .isInstanceOfSatisfying(UnconfirmedRemovalException.class, e ->
                        assertThat(e.wouldRemove()).extracting(UserSummary::username)
                                .containsExactly(new Username("bob")));

        assertThat(exists(user("alice"))).isTrue();
        assertThat(exists(user("bob"))).isTrue();
        assertThat(service.listApplications()).hasSize(2);
    }

    @Test
    void should_match_what_delete_would_remove_when_previewing() {
        assertThat(service.usersRemovedByDeletingApplication(application("crm")))
                .extracting(UserSummary::username).containsExactly(new Username("bob"));
        assertThat(service.usersRemovedByDeletingRole(application("crm"), role("crm/viewer"))).isEmpty();
    }

    @Test
    void should_report_not_found_when_the_role_belongs_to_another_application() {
        ApplicationId billing = application("billing");
        RoleId crmAdmin = role("crm/admin");

        assertThatThrownBy(() -> service.deleteRole(new DeleteRoleCommand(billing, crmAdmin, Set.of(user("bob")))))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.usersRemovedByDeletingRole(billing, crmAdmin))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.updateRole(new UpdateRoleCommand(billing, crmAdmin, newRole("x"))))
                .isInstanceOf(NotFoundException.class);
        assertThat(exists(user("bob"))).isTrue();
    }

    @Test
    void should_report_not_found_when_the_application_is_unknown() {
        ApplicationId unknown = ApplicationId.next();

        assertThatThrownBy(() -> service.getApplication(unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.deleteApplication(new DeleteApplicationCommand(unknown, Set.of()))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.addRole(new AddRoleCommand(unknown, newRole("x")))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void should_update_application_and_role() {
        ApplicationId crm = application("crm");
        service.updateApplication(new UpdateApplicationCommand(
                crm, new ApplicationName("crm2"), new Email("c@bakaar.net"), new Description("d")));
        RoleId added = service.addRole(new AddRoleCommand(crm, newRole("auditor")));
        service.updateRole(new UpdateRoleCommand(crm, added, new NewRole(new RoleName("auditor2"), new Description("x"))));

        ApplicationDetails details = service.getApplication(crm);
        assertThat(details.name()).isEqualTo(new ApplicationName("crm2"));
        assertThat(details.roles()).extracting(r -> r.name().value()).contains("auditor2");
    }

    @Test
    @Timeout(60)
    void should_not_lose_a_concurrent_revoke_of_another_grant_when_deleting_an_application() throws Exception {
        ApplicationId crm = application("crm");
        UserId alice = user("alice");
        UserId bob = user("bob");
        try (Connection revoker = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password())) {
            revoker.setAutoCommit(false);
            try (PreparedStatement lock = revoker.prepareStatement("SELECT id FROM app_user WHERE id = ? FOR UPDATE");
                 PreparedStatement revoke = revoker.prepareStatement(
                         "DELETE FROM user_role WHERE user_id = ? AND role_id IN (?, ?)")) {
                lock.setLong(1, alice.value());
                lock.execute();
                revoke.setLong(1, alice.value());
                revoke.setLong(2, role("billing/admin").value());
                revoke.setLong(3, role("billing/viewer").value());
                revoke.executeUpdate();
                // alice now only holds crm/viewer, uncommitted

                CompletableFuture<Void> deletion = CompletableFuture.runAsync(
                        () -> service.deleteApplication(new DeleteApplicationCommand(crm, Set.of(bob))));
                awaitBlockedOnLock();
                assertThat(deletion).isNotDone();
                revoker.commit();

                assertThatThrownBy(() -> deletion.get(30, TimeUnit.SECONDS))
                        .hasCauseInstanceOf(UnconfirmedRemovalException.class)
                        .cause().isInstanceOfSatisfying(UnconfirmedRemovalException.class, e ->
                                assertThat(e.wouldRemove()).extracting(UserSummary::username)
                                        .containsExactlyInAnyOrder(new Username("alice"), new Username("bob")));
            }
        }
        assertThat(service.listApplications()).extracting(a -> a.name().value()).contains("crm");
        assertThat(exists(alice)).isTrue();
        assertThat(exists(bob)).isTrue();
    }

    @Test
    @Timeout(60)
    void should_block_the_role_deletion_when_a_user_creation_is_in_flight() throws Exception {
        ApplicationId crm = application("crm");
        RoleId crmAdmin = role("crm/admin");
        UserId bob = user("bob");
        UserId victor = new UserId(Ids.next());
        try (Connection creator = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password())) {
            creator.setAutoCommit(false);
            createUserHolding(creator, victor, "victor", crmAdmin);
            // victor and his only grant exist, uncommitted, as in the middle of createUser

            CompletableFuture<Void> deletion = CompletableFuture.runAsync(
                    () -> service.deleteRole(new DeleteRoleCommand(crm, crmAdmin, Set.of(bob))));
            awaitBlockedOnLock();
            assertThat(deletion).isNotDone();
            creator.commit();

            assertThatThrownBy(() -> deletion.get(30, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(UnconfirmedRemovalException.class)
                    .cause().isInstanceOfSatisfying(UnconfirmedRemovalException.class, e ->
                            assertThat(e.wouldRemove()).extracting(UserSummary::id)
                                    .containsExactlyInAnyOrder(bob, victor));
        }
        assertThat(service.getApplication(crm).roles()).extracting(RoleDetails::id).contains(crmAdmin);
        assertThat(grantCount(victor)).isEqualTo(1);
    }

    @Test
    @Timeout(60)
    void should_block_the_application_deletion_when_a_user_creation_is_in_flight() throws Exception {
        ApplicationId crm = application("crm");
        UserId bob = user("bob");
        UserId victor = new UserId(Ids.next());
        try (Connection creator = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password())) {
            creator.setAutoCommit(false);
            createUserHolding(creator, victor, "victor", role("crm/admin"));

            CompletableFuture<Void> deletion = CompletableFuture.runAsync(
                    () -> service.deleteApplication(new DeleteApplicationCommand(crm, Set.of(bob))));
            awaitBlockedOnLock();
            assertThat(deletion).isNotDone();
            creator.commit();

            assertThatThrownBy(() -> deletion.get(30, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(UnconfirmedRemovalException.class)
                    .cause().isInstanceOfSatisfying(UnconfirmedRemovalException.class, e ->
                            assertThat(e.wouldRemove()).extracting(UserSummary::id)
                                    .containsExactlyInAnyOrder(bob, victor));
        }
        assertThat(service.listApplications()).extracting(a -> a.name().value()).contains("crm");
        assertThat(grantCount(victor)).isEqualTo(1);
    }

    @Test
    @Timeout(60)
    void should_wait_for_the_deletion_when_adding_a_role_during_an_application_deletion() throws Exception {
        ApplicationId crm = application("crm");
        try (Connection deleter = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password())) {
            deleter.setAutoCommit(false);
            try (PreparedStatement delete = deleter.prepareStatement("DELETE FROM application WHERE id = ?")) {
                delete.setLong(1, crm.value());
                delete.executeUpdate();
            }

            CompletableFuture<RoleId> adding = CompletableFuture.supplyAsync(
                    () -> service.addRole(new AddRoleCommand(crm, newRole("auditor"))));
            awaitBlockedOnLock();
            assertThat(adding).isNotDone();
            deleter.commit();

            assertThatThrownBy(() -> adding.get(30, TimeUnit.SECONDS)).hasCauseInstanceOf(NotFoundException.class);
        }
    }

    @Test
    void should_report_conflicts_when_an_update_duplicates_a_name() {
        ApplicationId crm = application("crm");
        ApplicationId billing = application("billing");

        assertThatThrownBy(() -> service.updateApplication(new UpdateApplicationCommand(
                crm, new ApplicationName("billing"), new Email("c@bakaar.net"), Description.EMPTY)))
                .isInstanceOfSatisfying(NameConflictException.class, e -> assertThat(e.field()).isEqualTo("name"));
        assertThatThrownBy(() -> service.addRole(new AddRoleCommand(billing, newRole("admin"))))
                .isInstanceOfSatisfying(NameConflictException.class, e ->
                        assertThat(e.field()).isEqualTo("roleName"));
        assertThatThrownBy(() -> service.updateRole(new UpdateRoleCommand(billing, role("billing/viewer"), newRole("admin"))))
                .isInstanceOfSatisfying(NameConflictException.class, e ->
                        assertThat(e.field()).isEqualTo("roleName"));
    }

    @Test
    void should_leave_no_roles_behind_when_a_creation_fails() {
        var command = new CreateApplicationCommand(new ApplicationName("billing"), new Email("x@bakaar.net"),
                Description.EMPTY, List.of(newRole("ghost")));

        assertThatThrownBy(() -> service.createApplication(command)).isInstanceOf(NameConflictException.class);

        assertThat(service.listApplications()).flatExtracting(a -> a.roles())
                .extracting(r -> r.name().value()).doesNotContain("ghost");
    }

    private void awaitBlockedOnLock() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        try (Connection monitor = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password());
             PreparedStatement query = monitor.prepareStatement("SELECT count(*) FROM pg_stat_activity"
                     + " WHERE wait_event_type = 'Lock' AND datname = current_database()")) {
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
        throw new AssertionError("the use case never blocked on the lock");
    }

    private static void createUserHolding(Connection connection, UserId user, String username, RoleId role)
            throws Exception {
        try (PreparedStatement insertUser = connection.prepareStatement(
                "INSERT INTO app_user (id, username) VALUES (?, ?)");
             PreparedStatement grant = connection.prepareStatement(
                     "INSERT INTO user_role (user_id, role_id) VALUES (?, ?)")) {
            insertUser.setLong(1, user.value());
            insertUser.setString(2, username);
            insertUser.executeUpdate();
            grant.setLong(1, user.value());
            grant.setLong(2, role.value());
            grant.executeUpdate();
        }
    }

    private int grantCount(UserId user) throws Exception {
        try (Connection connection = DriverManager.getConnection(
                database.jdbcUrl(), database.username(), database.password());
             PreparedStatement query = connection.prepareStatement(
                     "SELECT count(*) FROM user_role WHERE user_id = ?")) {
            query.setLong(1, user.value());
            try (ResultSet rs = query.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private boolean exists(UserId id) {
        return transactions.inTransaction(() -> users.find(id)).isPresent();
    }

    private static NewRole newRole(String name) {
        return new NewRole(new RoleName(name), Description.EMPTY);
    }

    private ApplicationId application(String name) {
        return new ApplicationId(database.idOf("application", name));
    }

    private RoleId role(String appAndRole) {
        return new RoleId(database.idOf("role", appAndRole));
    }

    private UserId user(String username) {
        return new UserId(database.idOf("app_user", username));
    }
}
