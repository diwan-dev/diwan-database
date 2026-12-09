package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.contracts.error.ErrorKind;
import org.junit.jupiter.api.Test;

class DatabaseConfigExceptionTest {

    @Test
    void carriesTheInvalidConfigCodeWithAnEmptyContext() {
        DatabaseConfigException e = new DatabaseConfigException("bad value", "main", "host");

        assertEquals(DiwanDatabaseErrorCode.INVALID_CONFIG, e.errorCode());
        assertEquals(ErrorKind.CONFIG, e.errorCode().kind());
        assertTrue(e.context().isEmpty());
        assertEquals("diwan.database.INVALID_CONFIG: bad value", e.getMessage());
        assertEquals("main", e.connection().get());
        assertEquals("host", e.key().get());
    }

    @Test
    void acceptsAMissingConnectionAndKey() {
        DatabaseConfigException e = new DatabaseConfigException("bad value", null, null);

        assertFalse(e.connection().isPresent());
        assertFalse(e.key().isPresent());
        assertTrue(e.context().isEmpty());
    }
}
