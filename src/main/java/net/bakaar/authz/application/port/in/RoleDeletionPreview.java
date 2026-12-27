package net.bakaar.authz.application.port.in;

import java.util.List;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UserSummary;

/** The users that deleting a role would remove. */
public interface RoleDeletionPreview {

    List<UserSummary> usersRemovedByDeletingRole(ApplicationId app, RoleId role);
}
