package net.bakaar.authz.application.port.in;

import java.util.Objects;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.NewRole;
import net.bakaar.authz.domain.RoleId;

public record UpdateRoleCommand(ApplicationId application, RoleId role, NewRole update) {

    public UpdateRoleCommand {
        Objects.requireNonNull(application, "application must not be null");
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(update, "update must not be null");
    }
}
