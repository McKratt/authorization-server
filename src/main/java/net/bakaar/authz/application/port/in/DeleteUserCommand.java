package net.bakaar.authz.application.port.in;

import java.util.Objects;
import net.bakaar.authz.domain.UserId;

public record DeleteUserCommand(UserId user) {

    public DeleteUserCommand {
        Objects.requireNonNull(user, "user must not be null");
    }
}
