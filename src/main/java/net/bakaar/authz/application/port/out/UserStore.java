package net.bakaar.authz.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.bakaar.authz.domain.RoleId;
import net.bakaar.authz.domain.UserAccess;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.UserSummary;
import net.bakaar.authz.domain.Username;

public interface UserStore {

    void insert(UserId id, Username username);

    boolean rename(UserId id, Username username);

    boolean delete(UserId id);

    /** Locks the user row until the transaction ends; returns whether the user exists. */
    boolean lock(UserId id);

    Optional<UserAccess> find(UserId id);

    /** Sorted by username. */
    List<UserAccess> findAll();

    /** Deletes the candidates that still hold no role; returns those actually deleted. */
    List<UserSummary> deleteUsersWithoutRoles(Collection<UserId> candidates);

    /** Idempotent: already held roles are ignored. */
    void grant(UserId user, Set<RoleId> roles);

    boolean revoke(UserId user, RoleId role);

    /** Users (optionally only one) whose every role is among {@code removed}, i.e. who would be left without grant. */
    List<UserSummary> usersLosingAllRoles(Set<RoleId> removed, Optional<UserId> onlyUser);

    /**
     * Locks, in id order, every user holding one of {@code roles}, so a concurrent change to their grants
     * waits until this transaction ends. Call before {@link #usersLosingAllRoles}.
     */
    void lockUsersHolding(Set<RoleId> roles);
}
