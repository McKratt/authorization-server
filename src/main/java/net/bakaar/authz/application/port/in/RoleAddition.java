package net.bakaar.authz.application.port.in;

import net.bakaar.authz.domain.RoleId;

/** Adds a role to an application. */
public interface RoleAddition {

    RoleId addRole(AddRoleCommand command);
}
