package net.bakaar.authz.application.port.in;


/** Deletes a user and their grants. */
public interface UserDeletion {

    void deleteUser(DeleteUserCommand command);
}
