package net.bakaar.authz.application.service;

import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.bakaar.authz.domain.Authorization;
import net.bakaar.authz.domain.Role;
import net.bakaar.authz.domain.Username;
import net.bakaar.authz.application.port.in.AuthorizationManagement;
import net.bakaar.authz.application.port.in.AuthorizationQuery;
import net.bakaar.authz.application.port.out.AuthorizationStore;
import net.bakaar.authz.application.port.out.AccessTokenVerifier;

@RequiredArgsConstructor
public class AuthorizationService implements AuthorizationManagement {

    private final AccessTokenVerifier accessTokenVerifier;
    private final AuthorizationStore authorizations;

    @Override
    public Optional<Authorization> getAuthorization(AuthorizationQuery query) {
        Username username = accessTokenVerifier.verify(query.accessToken());
        Set<Role> roles = authorizations.loadRoles(username, query.application());
        return Authorization.of(username, query.application(), roles);
    }
}
