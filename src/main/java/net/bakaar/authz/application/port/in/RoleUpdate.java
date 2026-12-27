package net.bakaar.authz.application.port.in;


/** Changes a role of an application. */
public interface RoleUpdate {

    void updateRole(UpdateRoleCommand command);
}
