package com.reviewalert.util;

/** Cutting text to a length in Java characters. */
public final class TextCut {

    private TextCut() {
    }

    /** Cuts to {@code max} Java characters without splitting a surrogate pair (an emoji). */
    public static String cut(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = max;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
