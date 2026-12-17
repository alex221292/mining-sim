package miningsim.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlCompatibilityCheckTest {
    @Test void unknownProfileRequiresSuccessfulLegacyProbe() {
        assertDoesNotThrow(() -> GlCompatibilityCheck.verifyContext(true, false, false, 0));
        assertDoesNotThrow(() -> GlCompatibilityCheck.verifyLegacyProbe(0));
        assertThrows(IllegalStateException.class, () -> GlCompatibilityCheck.verifyLegacyProbe(0x502));
    }

    @Test void rejectsUnsupportedCoreForwardAndFailedQueries() {
        assertThrows(IllegalStateException.class, () -> GlCompatibilityCheck.verifyContext(false, false, false, 0));
        assertThrows(IllegalStateException.class, () -> GlCompatibilityCheck.verifyContext(true, false, true, 0));
        assertThrows(IllegalStateException.class, () -> GlCompatibilityCheck.verifyContext(true, true, false, 0));
        assertThrows(IllegalStateException.class, () -> GlCompatibilityCheck.verifyContext(true, false, false, 0x500));
    }
}
