package net.bakaar.authz.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import net.bakaar.authz.domain.ApplicationDetails;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.ApplicationName;
import net.bakaar.authz.domain.ApplicationSummary;
import net.bakaar.authz.domain.Description;
import net.bakaar.authz.domain.Email;
import net.bakaar.authz.domain.NameConflictException;
import net.bakaar.authz.domain.NewRole;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.RoleName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApplicationPersistenceAdapterIT {

    private StoreFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new StoreFixture();
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    @Test
    void should_count_distinct_users_when_finding_all_applications() {
        List<ApplicationSummary> all = fixture.transactions.inTransaction(fixture.applications::findAll);

        ApplicationSummary billing = byName(all, "billing");
        ApplicationSummary crm = byName(all, "crm");
        assertThat(billing.userCount()).isEqualTo(1);
        assertThat(crm.userCount()).isEqualTo(2);
        assertThat(billing.roles()).extracting(r -> r.name().value()).containsExactly("admin", "viewer");
        assertThat(billing.responsible().value()).isEqualTo("billing@bakaar.net");
    }

    @Test
    void should_throw_name_conflict_when_a_role_name_is_duplicated_in_the_application() {
        ApplicationId billing = new ApplicationId(fixture.database.idOf("application", "billing"));
        ApplicationId crm = new ApplicationId(fixture.database.idOf("application", "crm"));
        NewRole auditor = new NewRole(new RoleName("auditor"), Description.EMPTY);
        fixture.transactions.run(() -> fixture.applications.insertRole(billing, RoleId.next(), auditor));

        assertThatThrownBy(() -> fixture.transactions.run(
                () -> fixture.applications.insertRole(billing, RoleId.next(), auditor)))
                .isInstanceOfSatisfying(NameConflictException.class, e -> assertThat(e.field()).isEqualTo("roleName"));
        fixture.transactions.run(() -> fixture.applications.insertRole(crm, RoleId.next(), auditor));

        assertThat(fixture.transactions.inTransaction(() -> fixture.applications.roleIds(crm))).hasSize(3);
    }

    @Test
    void should_throw_name_conflict_when_the_application_name_is_duplicated() {
        assertThatThrownBy(() -> fixture.transactions.run(() -> fixture.applications.insert(
                ApplicationId.next(), new ApplicationName("billing"), new Email("x@bakaar.net"), Description.EMPTY)))
                .isInstanceOfSatisfying(NameConflictException.class, e -> assertThat(e.field()).isEqualTo("name"));
    }

    @Test
    void should_store_a_blank_description_as_null_and_read_it_back() {
        ApplicationId id = ApplicationId.next();
        fixture.transactions.run(() -> {
            fixture.applications.insert(id, new ApplicationName("wiki"), new Email("wiki@bakaar.net"),
                    new Description("  Knowledge  "));
            fixture.applications.insertRole(id, RoleId.next(), new NewRole(new RoleName("editor"), Description.EMPTY));
        });

        ApplicationDetails details = fixture.transactions.inTransaction(() -> fixture.applications.find(id)).orElseThrow();

        assertThat(details.description().value()).isEqualTo("Knowledge");
        assertThat(details.roles()).singleElement().satisfies(r -> {
            assertThat(r.description()).isEqualTo(Description.EMPTY);
            assertThat(r.userCount()).isZero();
        });
        assertThat(fixture.transactions.inTransaction(() -> fixture.applications.update(
                id, new ApplicationName("wiki"), new Email("wiki@bakaar.net"), Description.EMPTY))).isTrue();
        assertThat(fixture.transactions.inTransaction(() -> fixture.applications.delete(id))).isTrue();
        assertThat(fixture.transactions.inTransaction(() -> fixture.applications.find(id))).isEmpty();
    }

    @Test
    void should_report_only_rows_of_the_application_when_locking() {
        ApplicationId billing = new ApplicationId(fixture.database.idOf("application", "billing"));
        RoleId billingAdmin = new RoleId(fixture.database.idOf("role", "billing/admin"));
        RoleId billingViewer = new RoleId(fixture.database.idOf("role", "billing/viewer"));
        RoleId crmAdmin = new RoleId(fixture.database.idOf("role", "crm/admin"));
        ApplicationId unknown = ApplicationId.next();

        fixture.transactions.run(() -> {
            assertThat(fixture.applications.lockAgainstDeletion(billing)).isTrue();
            assertThat(fixture.applications.lockAgainstDeletion(unknown)).isFalse();
            assertThat(fixture.applications.lockForDeletion(billing)).isTrue();
            assertThat(fixture.applications.lockForDeletion(unknown)).isFalse();
            assertThat(fixture.applications.lockRolesAgainstDeletion(billing, Set.of(billingAdmin, crmAdmin)))
                    .containsExactly(billingAdmin);
            assertThat(fixture.applications.lockRolesAgainstDeletion(billing, Set.of())).isEmpty();
            assertThat(fixture.applications.lockRoleForDeletion(billing, billingViewer)).isTrue();
            assertThat(fixture.applications.lockRoleForDeletion(billing, crmAdmin)).isFalse();
            assertThat(fixture.applications.lockRolesForDeletion(billing))
                    .containsExactlyInAnyOrder(billingAdmin, billingViewer);
            assertThat(fixture.applications.lockRolesForDeletion(unknown)).isEmpty();
        });
    }

    private static ApplicationSummary byName(List<ApplicationSummary> all, String name) {
        return all.stream().filter(a -> a.name().value().equals(name)).findFirst().orElseThrow();
    }
}
