package net.bakaar.authz.application.port.in;

import java.util.List;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UnconfirmedRemovalException;
import net.bakaar.authz.domain.UserAccess;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.UserSummary;

/** Users and their grants. */
public interface UserManagement {

    /** Sorted by username. */
    List<UserAccess> listUsers();

    UserAccess getUser(UserId id);

    UserId createUser(CreateUserCommand command);

    /** Renames a user. */
    void renameUser(RenameUserCommand command);

    /** Deletes a user and their grants. */
    void deleteUser(DeleteUserCommand command);

    /** Roles already held are ignored. */
    void grantRoles(GrantRolesCommand command);

    /** @throws UnconfirmedRemovalException when revoking the user's last role and the user is not confirmed for removal */
    void revokeRole(RevokeRoleCommand command);

    /** The users that revoking a role would remove. */
    List<UserSummary> usersRemovedByRevoking(UserId user, RoleId role);
}
