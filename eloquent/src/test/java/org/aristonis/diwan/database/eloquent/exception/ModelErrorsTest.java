// --- about start ---
// desc: Tests the model-not-found, multiple-records and mass-assignment errors.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;

class ModelErrorsTest {

    private static final Class<Model> POST = Model.class;

    @Test
    void modelNotFoundCarriesCodeKindAndContext() {
        ModelNotFoundException e = new ModelNotFoundException(POST, Arrays.asList(7, 9));

        assertEquals(DiwanDatabaseErrorCode.MODEL_NOT_FOUND, e.errorCode());
        assertEquals(ErrorKind.DATA, e.errorCode().kind());
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("model", POST.getName());
        expected.put("count", 2);
        assertEquals(expected, e.context());
    }

    @Test
    void modelNotFoundMessageHoldsNoIdValueButGetIdsDoes() {
        ModelNotFoundException e = new ModelNotFoundException(POST, Arrays.asList(70123, 90456));

        assertFalse(e.getMessage().contains("70123"));
        assertFalse(e.getMessage().contains("90456"));
        assertEquals(Arrays.asList("70123", "90456"), e.getIds());
    }

    @Test
    void modelNotFoundWithoutIdsHasCountZero() {
        ModelNotFoundException e = new ModelNotFoundException(POST, Collections.emptyList());

        assertEquals(0, e.context().get("count"));
        assertTrue(e.getMessage().endsWith("[" + POST.getName() + "]."));
    }

    @Test
    void multipleRecordsFoundCarriesCodeKindAndContext() {
        MultipleRecordsFoundException e = new MultipleRecordsFoundException(2);

        assertEquals(DiwanDatabaseErrorCode.MULTIPLE_RECORDS_FOUND, e.errorCode());
        assertEquals(ErrorKind.DATA, e.errorCode().kind());
        assertEquals(Collections.singletonMap("count", 2), e.context());
    }

    @Test
    void massAssignmentCarriesCodeKindAndContext() {
        MassAssignmentException e = MassAssignmentException.dropped(POST, Arrays.asList("role", "level"));

        assertEquals(DiwanDatabaseErrorCode.MASS_ASSIGNMENT, e.errorCode());
        assertEquals(ErrorKind.USAGE, e.errorCode().kind());
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("model", POST.getName());
        expected.put("attributes", "role, level");
        assertEquals(expected, e.context());
    }

    @Test
    void massAssignmentListsAtMostTenNamesAndCountsTheRest() {
        List<String> names = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            names.add("k" + i);
        }

        MassAssignmentException e = MassAssignmentException.dropped(POST, names);

        assertEquals("k1, k2, k3, k4, k5, k6, k7, k8, k9, k10 and 2 more", e.context().get("attributes"));
        assertTrue(e.getMessage().contains("[k1, k2, k3, k4, k5, k6, k7, k8, k9, k10 and 2 more]"));
    }

    @Test
    void massAssignmentCutsLongNamesAndReplacesControlCharacters() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 70; i++) {
            longName.append('a');
        }

        MassAssignmentException e = MassAssignmentException.dropped(POST,
                Arrays.asList("bad\nkey", longName.toString()));

        String attributes = (String) e.context().get("attributes");
        assertEquals("bad?key, " + longName.substring(0, 64) + "...", attributes);
        assertFalse(e.getMessage().contains("\n"));
    }

    @Test
    void massAssignmentRefusalKeepsTheAddToFillableMessage() {
        MassAssignmentException e = new MassAssignmentException(POST, Collections.singletonList("title"));

        assertEquals("diwan.database.MASS_ASSIGNMENT: Add [title] to fillable property to allow mass assignment on ["
                + POST.getName() + "].", e.getMessage());
    }
}
