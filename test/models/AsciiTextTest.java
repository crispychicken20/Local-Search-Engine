package models;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AsciiTextTest {

    @Test
    void lowerCasesOnlyAsciiLettersAndKeepsLength() {
        String in = "Hello WORLD_42 Été";
        String out = AsciiText.toLowerAscii(in);
        assertEquals("hello world_42 Été", out);
        assertEquals(in.length(), out.length());
    }

    @Test
    void searchTextLinesUpWithOriginal() {
        Document d = new Document("t", "AbC dEf");
        assertEquals("abc def", d.searchText());
        assertEquals(d.text().length(), d.searchText().length());
    }
}
