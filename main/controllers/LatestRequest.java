package controllers;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Remembers which request was started most recently, so late results can be thrown away.
 *
 * <p>When the user picks document A and then document B quickly, the search for A may finish
 * after the search for B. Each request calls {@link #begin()} to get a ticket, and its result
 * is shown only if {@link #isCurrent(long)} still returns true for that ticket when the result
 * arrives. The ticket is a plain counter value, so no lock is needed: the counter is atomic and
 * a stale ticket can never become current again.
 */
public final class LatestRequest {

    /**
     * Holds the ticket of the newest request. Starts at 0, which no {@link #begin()} call
     * returns, so nothing is current before the first request.
     */
    private final AtomicLong latest = new AtomicLong();

    /**
     * Starts a new request and makes it the only current one.
     *
     * <p>Every call returns a different ticket, even when called from several threads at once.
     *
     * @return the ticket to pass to {@link #isCurrent(long)} when the result arrives
     */
    public long begin() {
        return latest.incrementAndGet();
    }

    /**
     * Tells whether no newer request has begun since the given ticket was issued.
     *
     * <p>Call this on the thread that will display the result. Checking the ticket before
     * showing a result keeps an older selection from overwriting a newer one.
     *
     * @param ticket a value previously returned by {@link #begin()}
     * @return true if {@code ticket} belongs to the newest request
     */
    public boolean isCurrent(long ticket) {
        // 0 is the "nothing started yet" value, never a real ticket, so it is never current.
        return ticket != 0L && latest.get() == ticket;
    }
}
