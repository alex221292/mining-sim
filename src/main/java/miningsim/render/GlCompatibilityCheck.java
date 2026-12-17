package miningsim.render;

/** Policy for an experimental renderer requiring both GLSL 1.20 and legacy GL operations. */
public final class GlCompatibilityCheck {
    private GlCompatibilityCheck() { }

    /** A zero profile mask is unknown, not proof of either profile. */
    public static void verifyContext(boolean supports21, boolean forwardCompatible, boolean coreProfile,
                                     int profileQueryError) {
        if (!supports21) throw new IllegalStateException("OpenGL 2.1 required");
        if (profileQueryError != 0)
            throw new IllegalStateException("OpenGL profile query error 0x" + Integer.toHexString(profileQueryError));
        if (forwardCompatible || coreProfile)
            throw new IllegalStateException("Legacy OpenGL functions required; core/forward-compatible context is unsupported");
    }

    /** The driver must actually accept the legacy operations regardless of the advertised mask. */
    public static void verifyLegacyProbe(int error) {
        if (error != 0) throw new IllegalStateException("Legacy OpenGL probe failed: 0x" + Integer.toHexString(error));
    }
}
