package net.bakaar.authz.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record NewRole(RoleName name, Description description) {

    /**
     * Role names are unique within an application.
     *
     * @return an unmodifiable copy of {@code roles}
     * @throws InvalidInputException when two roles have the same name
     */
    public static List<NewRole> withDistinctNames(List<NewRole> roles) {
        Set<RoleName> names = new HashSet<>();
        for (NewRole role : roles) {
            if (!names.add(role.name())) {
                throw new InvalidInputException(Map.of("roleName", "Role names must be unique"));
            }
        }
        return List.copyOf(roles);
    }
}
