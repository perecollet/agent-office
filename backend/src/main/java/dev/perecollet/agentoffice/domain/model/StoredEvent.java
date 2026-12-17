package dev.perecollet.agentoffice.domain.model;

/** @param sequence given by the server in arrival order, unlike the id and the time, which come from the hook */
public record StoredEvent(long sequence, HookEvent event) {

}
