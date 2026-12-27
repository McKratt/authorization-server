package net.bakaar.authz.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantRulesTest {

    private static final RoleId ROLE = new RoleId(1);
    private static final RoleId OTHER_ROLE = new RoleId(2);
    private static final Username ALICE = new Username("alice");
    private static final ApplicationName CRM = new ApplicationName("crm");

    @Test
    void should_reject_the_grant_when_a_role_is_not_in_the_application() {
        assertThatThrownBy(() -> RoleId.requireAllOfApplication(Set.of(ROLE, OTHER_ROLE), Set.of(ROLE)))
                .isInstanceOfSatisfying(InvalidInputException.class, e -> assertThat(e.fieldErrors())
                        .containsEntry("roleId", "Roles must belong to the selected application"));
    }

    @Test
    void should_accept_the_grant_when_all_roles_are_in_the_application() {
        assertThatCode(() -> RoleId.requireAllOfApplication(Set.of(ROLE), Set.of(ROLE))).doesNotThrowAnyException();
    }

    @Test
    void should_reject_an_empty_grant() {
        assertThatThrownBy(() -> RoleId.atLeastOne(Set.of())).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_reject_new_roles_when_names_are_duplicated() {
        NewRole reader = new NewRole(new RoleName("reader"), Description.EMPTY);

        assertThatThrownBy(() -> NewRole.withDistinctNames(List.of(reader, reader)))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_grant_no_authorization_when_the_user_has_no_role() {
        assertThat(Authorization.of(ALICE, CRM, Set.of())).isEmpty();
    }

    @Test
    void should_grant_an_authorization_when_the_user_has_a_role() {
        Set<Role> roles = Set.of(new Role("admin"));

        assertThat(Authorization.of(ALICE, CRM, roles)).contains(new Authorization(ALICE, CRM, roles));
    }
}
