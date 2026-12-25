package com.reviewalert.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextCutTest {

    @Test
    void shortTextIsReturnedAsIs() {
        assertThat(TextCut.cut("hello", 10)).isEqualTo("hello");
        assertThat(TextCut.cut("hello", 5)).isEqualTo("hello");
    }

    @Test
    void longTextIsCutToTheLimit() {
        assertThat(TextCut.cut("abcdef", 3)).isEqualTo("abc");
    }

    @Test
    void anEmojiAtTheLimitIsDroppedWhole() {
        assertThat(TextCut.cut("ab😡cd", 3)).isEqualTo("ab");
    }

    @Test
    void anEmojiThatFitsIsKept() {
        assertThat(TextCut.cut("ab😡cd", 4)).isEqualTo("ab😡");
    }
}
