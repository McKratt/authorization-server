package net.bakaar.authz.application.port.in;


/** Renames a user. */
public interface UserRenaming {

    void renameUser(RenameUserCommand command);
}
