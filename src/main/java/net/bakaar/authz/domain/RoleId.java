package net.bakaar.authz.domain;

import java.util.Map;
import java.util.Set;
import net.bakaar.authz.common.Ids;

public record RoleId(long value) {

    public static RoleId parse(String text) {
        return new RoleId(Parsing.positiveId(text, "Role"));
    }

    public static RoleId next() {
        return new RoleId(Ids.next());
    }

    public String asString() {
        return Long.toString(value);
    }

    /**
     * Every user keeps at least one grant, so a user cannot be created or granted an empty set of roles.
     *
     * @return an unmodifiable copy of {@code roles}
     * @throws InvalidInputException when {@code roles} is empty
     */
    public static Set<RoleId> atLeastOne(Set<RoleId> roles) {
        if (roles.isEmpty()) {
            throw new InvalidInputException(Map.of("roleId", "Select at least one role"));
        }
        return Set.copyOf(roles);
    }

    /**
     * Roles belong to one application: a grant may only name roles of the selected application.
     *
     * @param requested the roles of the grant
     * @param ofApplication those of {@code requested} that were found in the application
     * @throws InvalidInputException when a requested role is not in the application
     */
    public static void requireAllOfApplication(Set<RoleId> requested, Set<RoleId> ofApplication) {
        if (!ofApplication.containsAll(requested)) {
            throw new InvalidInputException(Map.of("roleId", "Roles must belong to the selected application"));
        }
    }
}
