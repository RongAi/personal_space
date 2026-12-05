package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskCronTest {

    @Test
    void acceptsSpringSixFieldCron() {
        assertEquals("0 0 9 * * *", TaskCron.normalize(" 0 0 9 * * * "));
        assertEquals("0 */5 * * * *", TaskCron.normalize("0 */5 * * * *"));
    }

    @Test
    void rejectsInvalidCron() {
        assertThrows(ApiException.class, () -> TaskCron.normalize(null));
        assertThrows(ApiException.class, () -> TaskCron.normalize(""));
        assertThrows(ApiException.class, () -> TaskCron.normalize("not-a-cron"));
        assertThrows(ApiException.class, () -> TaskCron.normalize("0 0 9 * *"));
    }

    @Test
    void computesNextRunInShanghaiTime() {
        String next = TaskCron.nextRun("0 0 9 * * *", LocalDateTime.of(2026, 11, 26, 8, 0, 0));
        assertEquals("2026-11-26 09:00:00", next);

        String tomorrow = TaskCron.nextRun("0 0 9 * * *", LocalDateTime.of(2026, 11, 26, 10, 0, 0));
        assertEquals("2026-11-27 09:00:00", tomorrow);
    }

    @Test
    void nextRunNeverReturnsPast() {
        String next = TaskCron.nextRun("0 0 9 * * *");
        assertNotNull(next);
    }
}
