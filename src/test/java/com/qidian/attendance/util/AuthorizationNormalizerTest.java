package com.qidian.attendance.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthorizationNormalizerTest {

    @Test
    void addsBearerWhenMissing() {
        assertEquals("Bearer abc.def", AuthorizationNormalizer.normalize("abc.def"));
    }

    @Test
    void keepsBearerWhenPresent() {
        assertEquals("Bearer abc.def", AuthorizationNormalizer.normalize("Bearer abc.def"));
    }

    @Test
    void normalizesSchemeCaseAndSpaces() {
        assertEquals("Bearer abc.def", AuthorizationNormalizer.normalize("  bearer   abc.def "));
    }

    @Test
    void rejectsBlank() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> AuthorizationNormalizer.normalize("   "));
        assertTrue(e.getMessage().contains("请先在页面填写"));

        assertThrows(IllegalArgumentException.class, () -> AuthorizationNormalizer.normalize(null));
    }

    @Test
    void rejectsBearerWithoutToken() {
        assertThrows(IllegalArgumentException.class, () -> AuthorizationNormalizer.normalize("Bearer"));
        assertThrows(IllegalArgumentException.class, () -> AuthorizationNormalizer.normalize("Bearer   "));
    }
}
