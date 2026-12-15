/**
 * Model, business rules and outbound ports. Plain Java only: depends on nothing but the JDK and
 * itself. No Spring, no JPA, no Lombok (Lombok leaves no trace in bytecode, so ArchUnit cannot
 * catch it).
 */
package dev.perecollet.agentoffice.domain;
