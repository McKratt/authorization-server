package net.bakaar.authz.application.port.in;

import java.util.List;
import net.bakaar.authz.domain.ApplicationDetails;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.ApplicationSummary;
import net.bakaar.authz.domain.NotFoundException;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UnconfirmedRemovalException;
import net.bakaar.authz.domain.UserSummary;

/** Applications and their roles. */
public interface ApplicationManagement {

    List<ApplicationSummary> listApplications();

    /** @throws NotFoundException when the application does not exist */
    ApplicationDetails getApplication(ApplicationId id);

    ApplicationId createApplication(CreateApplicationCommand command);

    void updateApplication(UpdateApplicationCommand command);

    /** @throws UnconfirmedRemovalException when {@code confirmedRemovals} differs from the users that would be removed */
    void deleteApplication(DeleteApplicationCommand command);

    /** The users that deleting an application would remove. */
    List<UserSummary> usersRemovedByDeletingApplication(ApplicationId id);

    /** Adds a role to an application. */
    RoleId addRole(AddRoleCommand command);

    /** Changes a role of an application. */
    void updateRole(UpdateRoleCommand command);

    /** @throws UnconfirmedRemovalException when {@code confirmedRemovals} differs from the users that would be removed */
    void deleteRole(DeleteRoleCommand command);

    /** The users that deleting a role would remove. */
    List<UserSummary> usersRemovedByDeletingRole(ApplicationId app, RoleId role);
}
