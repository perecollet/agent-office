package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.LoginAllowlist;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LogInTest {

	private static final User ALICE = new User(new OwnerId(UUID.randomUUID()), 7, "alice");

	@Mock
	private UserRepository users;

	private LogIn logIn(String... allowed) {
		return new LogIn(new LoginAllowlist(List.of(allowed)), users);
	}

	@Test
	void does_not_touch_the_users_of_a_login_that_is_not_allowed() {
		assertThatThrownBy(() -> logIn("alice").execute(8, "mallory")).isInstanceOf(LoginNotAllowedException.class);

		verifyNoInteractions(users);
	}

	@Test
	void lets_nobody_in_with_an_empty_allowlist() {
		assertThatThrownBy(() -> logIn().execute(7, "alice")).isInstanceOf(LoginNotAllowedException.class);

		verifyNoInteractions(users);
	}

	@Test
	void returns_a_known_user_with_the_same_id_and_nothing_changed() {
		when(users.findByGithubId(7)).thenReturn(Optional.of(ALICE));

		assertThat(logIn("alice").execute(7, "alice")).isEqualTo(ALICE);

		verify(users, never()).updateLogin(ALICE.id(), "alice");
	}

	@Test
	void keeps_the_user_when_the_login_changes_on_github() {
		when(users.findByGithubId(7)).thenReturn(Optional.of(ALICE));

		assertThat(logIn("alicia").execute(7, "alicia")).isEqualTo(new User(ALICE.id(), 7, "alicia"));

		verify(users).updateLogin(ALICE.id(), "alicia");
	}

	@Test
	void gives_the_first_user_the_existing_owner() {
		when(users.findByGithubId(7)).thenReturn(Optional.empty());
		when(users.claimSingleOwner(7, "alice")).thenReturn(true);

		assertThat(logIn("alice").execute(7, "alice")).isEqualTo(new User(OwnerId.SINGLE, 7, "alice"));

		verify(users, never()).create(any());
	}

	@Test
	void creates_a_user_with_a_new_owner_when_the_first_one_is_taken() {
		User stored = new User(new OwnerId(UUID.randomUUID()), 8, "bob");
		when(users.findByGithubId(8)).thenReturn(Optional.empty());
		when(users.claimSingleOwner(8, "bob")).thenReturn(false);
		when(users.create(argThat(user -> user.githubId() == 8 && user.login().equals("bob")
				&& !user.id().equals(OwnerId.SINGLE)))).thenReturn(stored);

		assertThat(logIn("bob").execute(8, "bob")).isEqualTo(stored);
	}

}
