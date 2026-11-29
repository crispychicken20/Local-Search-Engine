package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import models.Match;

class MatchNavigatorTest {

    private final List<Match> three = List.of(new Match(0, 2), new Match(5, 7), new Match(9, 11));

    @Test
    void startsAtFirstMatch() {
        MatchNavigator nav = new MatchNavigator(three);
        assertEquals(0, nav.currentIndex());
        assertEquals("1 of 3 matches", nav.statusText());
    }

    @Test
    void nextWrapsFromLastToFirst() {
        MatchNavigator nav = new MatchNavigator(three);
        assertEquals(new Match(5, 7), nav.next().orElseThrow());
        assertEquals(new Match(9, 11), nav.next().orElseThrow());
        assertEquals(new Match(0, 2), nav.next().orElseThrow());
    }

    @Test
    void previousWrapsFromFirstToLast() {
        MatchNavigator nav = new MatchNavigator(three);
        assertEquals(new Match(9, 11), nav.previous().orElseThrow());
        assertEquals("3 of 3 matches", nav.statusText());
    }

    @Test
    void emptyListIsSafe() {
        MatchNavigator nav = new MatchNavigator(List.of());
        assertEquals(-1, nav.currentIndex());
        assertTrue(nav.next().isEmpty());
        assertTrue(nav.previous().isEmpty());
        assertEquals("No matches", nav.statusText());
    }
}
