package miningsim.render;

/** Current, owner-thread proof for a column; unknown columns cannot supply sources. */
public interface DirectSkyProof {
    boolean ready(int x);
    /** First opaque world y, or world height if none; only valid when ready. */
    int firstOpaque(int x);
}
