package gg.drak.openduels.mode;

/** The rule set a mode's matches play by, beyond its kit and {@link Rules}. */
public enum MatchType {
    /** Last player standing wins the round. */
    STANDARD,
    /** No damage; the first to land the target number of full-strength sword hits wins. */
    BOXING,
    /** No damage; falling off the platform or touching water loses the round. */
    SUMO,
    /** No damage; only snow can be broken and falling loses the round. */
    SPLEEF,
    /** Score by jumping into the opponent's goal; deaths respawn at home. */
    BRIDGE,
    /** Respawn while your bed stands; break the enemy bed, then eliminate them. */
    BED_FIGHT,
    /** Five checkpoint beds; claim them in a line from your end to win. */
    BED_RUSH
}
