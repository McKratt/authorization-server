package net.bakaar.authz.application.port.in;

import java.util.Objects;
import java.util.Set;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UserId;

public record DeleteRoleCommand(ApplicationId application, RoleId role, Set<UserId> confirmedRemovals) {

    public DeleteRoleCommand {
        Objects.requireNonNull(application, "application must not be null");
        Objects.requireNonNull(role, "role must not be null");
        confirmedRemovals = Set.copyOf(confirmedRemovals);
    }
}
