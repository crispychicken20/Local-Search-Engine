package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

class LatestRequestTest {

    @Test
    void nothingIsCurrentBeforeTheFirstRequest() {
        LatestRequest latest = new LatestRequest();

        assertFalse(latest.isCurrent(0L));
        assertFalse(latest.isCurrent(1L));
    }

    @Test
    void newestTicketIsCurrent() {
        LatestRequest latest = new LatestRequest();

        long ticket = latest.begin();

        assertTrue(latest.isCurrent(ticket));
    }

    @Test
    void olderTicketBecomesStaleWhenNewerRequestBegins() {
        // 1. The user picks document A.
        LatestRequest latest = new LatestRequest();
        long ticketA = latest.begin();

        // 2. The user picks document B before A's result arrives.
        long ticketB = latest.begin();

        // 3. A's late result must be ignored; B's result is still shown.
        assertFalse(latest.isCurrent(ticketA));
        assertTrue(latest.isCurrent(ticketB));
    }

    @Test
    void ticketsAreStrictlyIncreasing() {
        LatestRequest latest = new LatestRequest();

        long first = latest.begin();
        long second = latest.begin();
        long third = latest.begin();

        assertTrue(first < second);
        assertTrue(second < third);
    }

    @Test
    void concurrentBeginsGiveUniqueTickets() throws Exception {
        LatestRequest latest = new LatestRequest();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            // 1. Four tasks each begin 1,000 requests at the same time.
            Set<Long> tickets = java.util.concurrent.ConcurrentHashMap.newKeySet();
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 4; t++) {
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < 1_000; i++) {
                        tickets.add(latest.begin());
                    }
                }));
            }

            // 2. Wait for all of them; an exception in a task surfaces here.
            for (Future<?> f : futures) {
                f.get();
            }

            // 3. No two begins shared a ticket, so the set holds all 4,000.
            assertEquals(4_000, tickets.size());
        } finally {
            pool.shutdownNow();
        }
    }
}
