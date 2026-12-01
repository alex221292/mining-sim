package miningsim.app;

/** Mutually exclusive user interactions; collection requires a fixed-block session. */
public enum InteractionMode {
    EDIT, MINING, COLLECT;

    public InteractionMode toggleMining() { return this == MINING ? EDIT : MINING; }
    public InteractionMode toggleCollection(boolean fixedSession) {
        return !fixedSession ? this : this == COLLECT ? EDIT : COLLECT;
    }
}
