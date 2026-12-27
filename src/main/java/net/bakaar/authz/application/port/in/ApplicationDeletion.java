package net.bakaar.authz.application.port.in;

import net.bakaar.authz.domain.UnconfirmedRemovalException;

public interface ApplicationDeletion {

    /** @throws UnconfirmedRemovalException when {@code confirmedRemovals} differs from the users that would be removed */
    void deleteApplication(DeleteApplicationCommand command);
}
