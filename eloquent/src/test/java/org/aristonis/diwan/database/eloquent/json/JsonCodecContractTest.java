// --- about start ---
// desc: Runs the contracts JsonEncoderContract kit on the standard codec's encoder, the locale
//   check alone.
// outline: verifyAllRulesPass, localeCheckPassesAlone
// --- about end ---
package org.aristonis.diwan.database.eloquent.json;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.aristonis.diwan.contracts.testing.ContractCheck;
import org.aristonis.diwan.contracts.testing.support.JsonEncoderContract;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

class JsonCodecContractTest {

    private static final String LOCALE_CHECK = "encoder.locale.numbersAndEscapesIgnoreLocale";

    private static JsonEncoderContract kit() {
        return new JsonEncoderContract(() -> JsonCodec.standard().encoder());
    }

    @Test
    void verifyAllRulesPass() {
        kit().verifyAll();
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void localeCheckPassesAlone() {
        int ran = 0;
        for (ContractCheck check : kit().checks()) {
            if (LOCALE_CHECK.equals(check.name())) {
                ran++;
                check.run();
            }
        }

        assertEquals(1, ran, "the locale check must exist in the kit");
    }
}
