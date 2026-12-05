package com.iohaus.asuka.agent;

import com.iohaus.asuka.store.ConflictNoteHit;
import java.util.List;
import java.util.Objects;

public record AgentResponse(
        boolean online,
        String mode,
        String answer,
        List<String> toolsUsed,
        List<ConflictNoteHit> referencedNotes) {

    public AgentResponse {
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(answer, "answer must not be null");
        toolsUsed = List.copyOf(Objects.requireNonNull(toolsUsed, "toolsUsed must not be null"));
        referencedNotes = List.copyOf(Objects.requireNonNull(referencedNotes, "referencedNotes must not be null"));
    }
}
