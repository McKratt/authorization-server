package net.bakaar.authz.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.then;

import java.util.Set;
import net.bakaar.authz.application.port.in.AuthorizationQuery;
import net.bakaar.authz.application.port.out.AccessTokenVerifier;
import net.bakaar.authz.application.port.out.AuthorizationStore;
import net.bakaar.authz.domain.AccessToken;
import net.bakaar.authz.domain.ApplicationName;
import net.bakaar.authz.domain.Authorization;
import net.bakaar.authz.domain.InvalidAccessTokenException;
import net.bakaar.authz.domain.Role;
import net.bakaar.authz.domain.Username;
import org.junit.jupiter.api.Test;

class AuthorizationServiceTest {

    private static final ApplicationName BILLING = new ApplicationName("billing");
    private static final Username ALICE = new Username("alice");
    private static final AccessToken TOKEN = new AccessToken("t");
    private static final AuthorizationQuery QUERY = new AuthorizationQuery(TOKEN, BILLING);

    private final AccessTokenVerifier verifier = mock(AccessTokenVerifier.class);
    private final AuthorizationStore store = mock(AuthorizationStore.class);
    private final AuthorizationService service = new AuthorizationService(verifier, store);

    @Test
    void should_look_up_the_roles_of_the_token_owner() {
        given(verifier.verify(TOKEN)).willReturn(ALICE);
        given(store.loadRoles(ALICE, BILLING)).willReturn(Set.of(new Role("admin")));

        assertThat(service.getAuthorization(QUERY))
                .contains(new Authorization(ALICE, BILLING, Set.of(new Role("admin"))));
    }

    @Test
    void should_return_empty_when_the_user_has_no_role() {
        given(verifier.verify(TOKEN)).willReturn(ALICE);
        given(store.loadRoles(ALICE, BILLING)).willReturn(Set.of());

        assertThat(service.getAuthorization(QUERY)).isEmpty();
    }

    @Test
    void should_not_touch_the_database_when_the_token_is_invalid() {
        given(verifier.verify(TOKEN)).willThrow(new InvalidAccessTokenException("bad"));

        assertThatThrownBy(() -> service.getAuthorization(QUERY)).isInstanceOf(InvalidAccessTokenException.class);

        then(store).shouldHaveNoInteractions();
    }

    @Test
    void should_redact_the_access_token_when_printed() {
        assertThat(new AccessToken("secret-token")).hasToString("AccessToken[***]");
    }
}
