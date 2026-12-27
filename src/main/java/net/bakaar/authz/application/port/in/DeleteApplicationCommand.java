package net.bakaar.authz.application.port.in;

import java.util.Objects;
import java.util.Set;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.UserId;

public record DeleteApplicationCommand(ApplicationId application, Set<UserId> confirmedRemovals) {

    public DeleteApplicationCommand {
        Objects.requireNonNull(application, "application must not be null");
        confirmedRemovals = Set.copyOf(confirmedRemovals);
    }
}
