package models;

/** Small text helpers that never change the length of a string. */
public final class AsciiText {

    private AsciiText() {
    }

    /**
     * Lower-cases only the ASCII letters A-Z. Unlike {@link String#toLowerCase()} this is
     * locale-independent and guaranteed to keep every character at the same index.
     */
    public static String toLowerAscii(String s) {
        int firstUpper = -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                firstUpper = i;
                break;
            }
        }
        if (firstUpper < 0) {
            return s; // already lower case, no copy needed
        }
        char[] chars = s.toCharArray();
        for (int i = firstUpper; i < chars.length; i++) {
            char c = chars[i];
            if (c >= 'A' && c <= 'Z') {
                chars[i] = (char) (c + ('a' - 'A'));
            }
        }
        return new String(chars);
    }

    /** Replaces line breaks and tabs with single spaces so a snippet fits on one table row. */
    public static String flattenWhitespace(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append(c == '\n' || c == '\r' || c == '\t' ? ' ' : c);
        }
        return sb.toString();
    }
}
