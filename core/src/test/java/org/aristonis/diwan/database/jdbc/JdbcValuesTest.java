// --- about start ---
// desc: Tests reading large objects, old date types, XML and arrays as plain Java values.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import javax.sql.rowset.serial.SerialBlob;
import javax.sql.rowset.serial.SerialClob;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.junit.jupiter.api.Test;

class JdbcValuesTest {

    private static final JdbcDialect GENERIC = GenericJdbcDialect.INSTANCE;

    @Test
    void readsLargeObjectsAndOldDateTypesAsPlainJavaValues() throws Exception {
        assertEquals("long text",
                JdbcValues.read(new SerialClob("long text".toCharArray()), GENERIC));
        assertArrayEquals(new byte[] {4, 5},
                (byte[]) JdbcValues.read(new SerialBlob(new byte[] {4, 5}), GENERIC));
        assertEquals(LocalDate.of(2026, 10, 30),
                JdbcValues.read(Date.valueOf("2026-10-30"), GENERIC));
        assertEquals(LocalTime.of(12, 30), JdbcValues.read(Time.valueOf("12:30:00"), GENERIC));
        assertEquals(LocalDateTime.of(2026, 10, 30, 12, 0),
                JdbcValues.read(Timestamp.valueOf("2026-10-30 12:00:00"), GENERIC));
        assertEquals("plain", JdbcValues.read("plain", GENERIC));
        assertEquals(null, JdbcValues.read(null, GENERIC));
    }

    @Test
    void readsXmlAsTextAndArraysAsListsAndFreesThem() throws Exception {
        java.util.concurrent.atomic.AtomicInteger freed = new java.util.concurrent.atomic.AtomicInteger();
        java.sql.SQLXML xml = (java.sql.SQLXML) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {java.sql.SQLXML.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getString")) {
                        return "<a/>";
                    }
                    freed.incrementAndGet();
                    return null;
                });
        java.sql.Array array = (java.sql.Array) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {java.sql.Array.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getArray")) {
                        return new Object[] {1, null, new SerialClob("x".toCharArray())};
                    }
                    if (method.getName().equals("free")) {
                        freed.incrementAndGet();
                        throw new java.sql.SQLException("free not supported");
                    }
                    return null;
                });

        assertEquals("<a/>", JdbcValues.read(xml, GENERIC));
        java.util.List<?> list = (java.util.List<?>) JdbcValues.read(array, GENERIC);

        assertEquals(java.util.Arrays.asList(1, null, "x"), list);
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, () -> list.clear());
        assertEquals(2, freed.get());
    }
}
