package com.personalspace.restart.content;

import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageQueryTest {

    @Test
    void secondPageUsesOneBasedOffset() {
        PageQuery page = PageQuery.of(2, 20, "  keyword  ");

        assertEquals(2, page.page());
        assertEquals(20, page.size());
        assertEquals(20, page.offset());
        assertEquals("keyword", page.q());
    }

    @Test
    void firstPageHasZeroOffsetAndBlankQueryIsIgnored() {
        PageQuery page = PageQuery.of(1, 20, "   ");

        assertEquals(0, page.offset());
        assertNull(page.q());
    }

    @Test
    void rejectsInvalidPageSizeAndQueryLength() {
        assertBadRequest(() -> PageQuery.of(0, 20, null));
        assertBadRequest(() -> PageQuery.of(1, 0, null));
        assertBadRequest(() -> PageQuery.of(1, 101, null));
        assertBadRequest(() -> PageQuery.of(1, 20, "x".repeat(101)));
    }

    private static void assertBadRequest(Executable call) {
        ApiException error = assertThrows(ApiException.class, call);
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("BAD_REQUEST", error.code());
    }
}
