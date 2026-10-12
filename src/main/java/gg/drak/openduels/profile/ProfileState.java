package gg.drak.openduels.profile;

public enum ProfileState {
    LOBBY,
    QUEUED,
    /** Fighting, or waiting out the countdown or end of a match. */
    MATCH,
    SPECTATING,
    /** Arranging a preset kit layout or building a custom kit. */
    EDITING
}
