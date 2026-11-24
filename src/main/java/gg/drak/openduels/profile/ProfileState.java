package gg.drak.openduels.profile;

public enum ProfileState {
    /** Playing survival normally: not queued, fighting, spectating or editing. */
    FREE,
    /** Waiting in a queue while still playing survival normally. */
    QUEUED,
    /** Fighting, or waiting out the countdown or end of a match. */
    MATCH,
    SPECTATING,
    /** Arranging a preset kit layout or building a custom kit. */
    EDITING,
    /** Setting up an arena in creative with the arena editor's tools. */
    ARENA_EDITING
}
