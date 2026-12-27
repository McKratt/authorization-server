package net.bakaar.authz.application.port.in;

import java.util.List;
import net.bakaar.authz.domain.ApplicationId;
import net.bakaar.authz.domain.UserSummary;

/** The users that deleting an application would remove. */
public interface ApplicationDeletionPreview {

    List<UserSummary> usersRemovedByDeletingApplication(ApplicationId id);
}
