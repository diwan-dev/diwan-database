// --- about start ---
// desc: Tests that core errors build the matching code, context and cause.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.internal.CoreErrors;
import org.junit.jupiter.api.Test;

class CoreErrorsTest {

    private static final String MESSAGE = "the message";

    private static void assertError(
            DiwanDatabaseErrorCode code, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": " + MESSAGE, error.getMessage());
    }

    private static Map<String, Object> context(Object... pairs) {
        Map<String, Object> context = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            context.put((String) pairs[i], pairs[i + 1]);
        }
        return context;
    }

    @Test
    void seederCycleCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.seederCycle(MESSAGE, "UsersSeeder");

        assertError(DiwanDatabaseErrorCode.SEEDER_CYCLE, context("seeder", "UsersSeeder"), error);
        assertNull(error.getCause());
    }

    @Test
    void missingConfigKeyCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.missingConfigKey(MESSAGE, "database.host");

        assertError(DiwanDatabaseErrorCode.MISSING_CONFIG_KEY, context("key", "database.host"), error);
        assertNull(error.getCause());
    }

    @Test
    void instantNotRepresentableCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.instantNotRepresentable(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void instantNotRepresentableKeepsTheCause() {
        ArithmeticException cause = new ArithmeticException("overflow");

        DiwanDatabaseException error = CoreErrors.instantNotRepresentable(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void configReadFailedCarriesItsCodeAndCause() {
        java.io.IOException cause = new java.io.IOException("unreadable");

        DiwanDatabaseException error = CoreErrors.configReadFailed(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.CONFIG_READ_FAILED, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void instantDataUnreadableCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.instantDataUnreadable(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INSTANT_DATA_UNREADABLE, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void nonFiniteBindingCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.nonFiniteBinding(MESSAGE);

        assertError(DiwanDatabaseErrorCode.NON_FINITE_BINDING, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void dateNotRepresentableCarriesItsCodeAndContext() {
        DiwanDatabaseException error = CoreErrors.dateNotRepresentable(MESSAGE);

        assertError(DiwanDatabaseErrorCode.DATE_NOT_REPRESENTABLE, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }
}
