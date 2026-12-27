package net.bakaar.authz.application.port.in;

import java.util.Objects;
import net.bakaar.authz.domain.UserId;
import net.bakaar.authz.domain.Username;

public record RenameUserCommand(UserId user, Username username) {

    public RenameUserCommand {
        Objects.requireNonNull(user, "user must not be null");
        Objects.requireNonNull(username, "username must not be null");
    }
}
