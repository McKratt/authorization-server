package net.bakaar.authz.domain;

import java.util.List;

/** A user with everything they may access; applications sorted by name. */
public record UserAccess(UserId id, Username username, List<ApplicationGrants> applications) {

    public UserAccess {
        applications = List.copyOf(applications);
    }

    public boolean holds(RoleId role) {
        return applications.stream()
                .flatMap(application -> application.roles().stream())
                .anyMatch(held -> held.id().equals(role));
    }
}
