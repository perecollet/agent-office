package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class HookEventTest {

	private static final UUID ID = UUID.randomUUID();
	private static final Instant OCCURRED_AT = Instant.parse("2026-12-17T10:00:00.123Z");
	private static final String LONG = "x".repeat(201);
	private static final String CUT = "x".repeat(200);

	@Test
	void cuts_every_text_to_200_characters() {
		HookEvent event = new HookEvent(ID, LONG, OCCURRED_AT, LONG, LONG, LONG, LONG,
				new ToolUse(LONG, LONG, LONG, LONG, LONG, LONG, 5L, true), LONG, LONG, LONG, LONG, LONG);

		assertThat(event).isEqualTo(new HookEvent(ID, CUT, OCCURRED_AT, CUT, CUT, CUT, CUT,
				new ToolUse(CUT, CUT, CUT, CUT, CUT, CUT, 5L, true), CUT, CUT, CUT, CUT, CUT));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 199, 200 })
	void keeps_texts_of_up_to_200_characters(int length) {
		String command = "x".repeat(length);

		assertThat(toolUse(command).command()).isEqualTo(command);
	}

	@Test
	void does_not_cut_an_emoji_in_half() {
		assertThat(toolUse("🏢".repeat(201)).command()).isEqualTo("🏢".repeat(200));
	}

	@Test
	void removes_the_nul_character_that_postgres_rejects() {
		assertThat(toolUse("a\0b").command()).isEqualTo("ab");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> event(ID, "Stop", OCCURRED_AT, "\0", "project"));
	}

	@Test
	void keeps_the_name_of_an_unknown_event_type() {
		assertThat(event(ID, "BrandNewEvent", OCCURRED_AT, "session", "project").type()).isEqualTo("BrandNewEvent");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", " " })
	void rejects_a_missing_required_text(String missing) {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> event(ID, missing, OCCURRED_AT, "session", "project"));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> event(ID, "Stop", OCCURRED_AT, missing, "project"));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> event(ID, "Stop", OCCURRED_AT, "session", missing));
	}

	@Test
	void rejects_a_missing_id_or_time() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> event(null, "Stop", OCCURRED_AT, "session", "project"));
		assertThatIllegalArgumentException().isThrownBy(() -> event(ID, "Stop", null, "session", "project"));
	}

	private static HookEvent event(UUID id, String type, Instant occurredAt, String sessionId, String project) {
		return new HookEvent(id, type, occurredAt, sessionId, project, null, null, null, null, null, null, null, null);
	}

	private static ToolUse toolUse(String command) {
		return new ToolUse("Bash", null, null, command, null, null, null, null);
	}

}
