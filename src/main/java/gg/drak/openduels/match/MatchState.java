package gg.drak.openduels.match;

public enum MatchState {
    /** Players are at their spawns and the countdown is running. */
    STARTING,
    FIGHTING,
    /** A round is over and the arena is resetting for the next. */
    ROUND_ENDING,
    /** The match is decided; players return to the lobby shortly. */
    ENDING,
    FINISHED
}
