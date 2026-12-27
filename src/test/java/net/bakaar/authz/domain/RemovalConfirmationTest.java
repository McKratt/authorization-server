package net.bakaar.authz.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RemovalConfirmationTest {

    private static final UserSummary ALICE = new UserSummary(UserId.parse("681472354872345601"), new Username("alice"));
    private static final UserSummary BOB = new UserSummary(UserId.parse("681472354872345602"), new Username("bob"));

    @Test
    void should_return_the_orphans_when_exactly_those_are_confirmed() {
        RemovalConfirmation confirmation = new RemovalConfirmation(List.of(ALICE, BOB), Set.of(BOB.id(), ALICE.id()));

        assertThat(confirmation.requireConfirmed()).containsExactlyInAnyOrder(ALICE.id(), BOB.id());
    }

    @Test
    void should_accept_the_change_when_it_orphans_nobody() {
        assertThat(new RemovalConfirmation(List.of(), Set.of()).requireConfirmed()).isEmpty();
    }

    @Test
    void should_reject_when_confirmations_are_missing() {
        RemovalConfirmation confirmation = new RemovalConfirmation(List.of(ALICE, BOB), Set.of(ALICE.id()));

        assertThatThrownBy(confirmation::requireConfirmed)
                .isInstanceOfSatisfying(UnconfirmedRemovalException.class,
                        e -> assertThat(e.wouldRemove()).containsExactly(ALICE, BOB));
    }

    @Test
    void should_reject_when_confirmed_users_are_not_orphaned() {
        RemovalConfirmation confirmation = new RemovalConfirmation(List.of(ALICE), Set.of(ALICE.id(), BOB.id()));

        assertThatThrownBy(confirmation::requireConfirmed).isInstanceOf(UnconfirmedRemovalException.class);
    }

    @Test
    void should_reject_confirmations_when_nobody_is_orphaned() {
        RemovalConfirmation confirmation = new RemovalConfirmation(List.of(), Set.of(ALICE.id()));

        assertThatThrownBy(confirmation::requireConfirmed)
                .isInstanceOfSatisfying(UnconfirmedRemovalException.class, e -> assertThat(e.wouldRemove()).isEmpty());
    }
}
