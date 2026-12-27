package net.bakaar.authz.application.port.in;

import java.util.Objects;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.NewRole;

public record AddRoleCommand(ApplicationId application, NewRole role) {

    public AddRoleCommand {
        Objects.requireNonNull(application, "application must not be null");
        Objects.requireNonNull(role, "role must not be null");
    }
}
