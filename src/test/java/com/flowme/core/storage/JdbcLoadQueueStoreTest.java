package com.flowme.core.storage;

import com.flowme.core.port.LoadQueueStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JdbcLoadQueueStoreTest {

    private JdbcLoadQueueStore queue;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        queue = new JdbcLoadQueueStore(db);
    }

    /** add игнорирует дубликаты запросов (без учёта регистра и лишних пробелов). */
    @Test
    void addIgnoresDuplicatesCaseInsensitive() {
        assertTrue(queue.add("Queen Bohemian", 1L));
        assertFalse(queue.add("  queen bohemian ", 2L));
        assertEquals(1, queue.pending().size());
        assertEquals("Queen Bohemian", queue.pending().get(0).query());
    }

    /** markDone убирает элемент из pending, остальные остаются. */
    @Test
    void markDoneRemovesFromPending() {
        queue.add("track one", null);
        queue.add("track two", 5L);
        long id = queue.pending().get(0).id();

        queue.markDone(id);

        List<LoadQueueStore.QueueItem> pending = queue.pending();
        assertEquals(1, pending.size());
        assertEquals("track two", pending.get(0).query());
    }

    /** После maxAttempts неудачных попыток элемент удаляется из очереди. */
    @Test
    void failedAttemptsEventuallyNotFound() {
        queue.add("unknown", null);
        long id = queue.pending().get(0).id();

        queue.recordFailedAttempt(id, 3);
        assertEquals(1, queue.pending().size());
        assertEquals(1, queue.pending().get(0).attempts());

        queue.recordFailedAttempt(id, 3);
        assertEquals(1, queue.pending().size());
        assertEquals(2, queue.pending().get(0).attempts());

        queue.recordFailedAttempt(id, 3);
        assertTrue(queue.pending().isEmpty());
    }

    /** pending возвращает элементы в порядке FIFO (первый добавленный — первый). */
    @Test
    void pendingOrderIsFifo() {
        queue.add("first", null);
        queue.add("second", null);
        queue.add("third", null);

        List<LoadQueueStore.QueueItem> pending = queue.pending();
        assertEquals(List.of("first", "second", "third"),
                pending.stream().map(LoadQueueStore.QueueItem::query).toList());
    }
}
