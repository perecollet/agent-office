package dev.perecollet.agentoffice.domain.model;

public record ToolUse(String name, String useId, String path, String command, String description,
		String subagentType, Long durationMs, Boolean interrupted) {

	public ToolUse {
		name = HookEvent.cut(name);
		useId = HookEvent.cut(useId);
		path = HookEvent.cut(path);
		command = HookEvent.cut(command);
		description = HookEvent.cut(description);
		subagentType = HookEvent.cut(subagentType);
	}

}
