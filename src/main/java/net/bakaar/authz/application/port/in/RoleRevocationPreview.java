package net.bakaar.authz.application.port.in;

import java.util.List;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.UserSummary;

/** The users that revoking a role would remove. */
public interface RoleRevocationPreview {

    List<UserSummary> usersRemovedByRevoking(UserId user, RoleId role);
}
