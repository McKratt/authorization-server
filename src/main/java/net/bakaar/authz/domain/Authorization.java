package net.bakaar.authz.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The roles a user holds for one application. Always contains at least one role.
 */
public record Authorization(Username username, ApplicationName application, Set<Role> roles) {

    public Authorization {
        Objects.requireNonNull(username, "username must not be null");
        Objects.requireNonNull(application, "application must not be null");
        roles = Set.copyOf(roles);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("an authorization needs at least one role");
        }
    }

    /** A user is authorized for an application only when they hold a role for it. */
    public static Optional<Authorization> of(Username username, ApplicationName application, Set<Role> roles) {
        return roles.isEmpty() ? Optional.empty() : Optional.of(new Authorization(username, application, roles));
    }
}
