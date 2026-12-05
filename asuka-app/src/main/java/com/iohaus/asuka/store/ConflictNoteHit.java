package com.iohaus.asuka.store;

import java.util.Objects;

public record ConflictNoteHit(String contextCode, String trench, String noteId, String noteText) {

    public ConflictNoteHit {
        Objects.requireNonNull(contextCode, "contextCode must not be null");
        Objects.requireNonNull(trench, "trench must not be null");
        Objects.requireNonNull(noteId, "noteId must not be null");
        Objects.requireNonNull(noteText, "noteText must not be null");
    }
}
