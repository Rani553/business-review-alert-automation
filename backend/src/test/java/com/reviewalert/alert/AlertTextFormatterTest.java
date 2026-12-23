package com.reviewalert.alert;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AlertTextFormatterTest {

    private static final String NO_SUGGESTION = "No suggestion could be generated this time.";

    private static AlertMessage message(String business, String reviewer, int stars, String text, String reply) {
        return new AlertMessage(business, reviewer, stars, text, reply);
    }

    @Test
    void normalMessage() {
        String text = AlertTextFormatter.format(
                message("Tunday Kababi", "Asha Rao", 1, "Cold food, rude staff.", "We are sorry to hear that."));

        assertThat(text).isEqualTo("""
                New negative review: Tunday Kababi
                Rating: 1/5 by Asha Rao

                "Cold food, rude staff."

                Suggested reply:
                We are sorry to hear that.""");
    }

    @Test
    void emptyReviewTextShowsNoText() {
        for (String empty : new String[] {null, "", "   ", "\n\t"}) {
            assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 2, empty, "Sorry.")))
                    .as("text: " + empty)
                    .contains("\n\n\"(no text)\"\n\n");
        }
    }

    @Test
    void nullReplyShowsTheNoSuggestionLine() {
        String text = AlertTextFormatter.format(message("Cafe", "Asha", 3, "Slow.", null));

        assertThat(text).endsWith("Suggested reply:\n" + NO_SUGGESTION);
    }

    @Test
    void blankReplyCountsAsNoReply() {
        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 3, "Slow.", "  \n ")))
                .endsWith("Suggested reply:\n" + NO_SUGGESTION);
    }

    @Test
    void aLongReviewIsCutTo1500CharactersWithAnEllipsis() {
        String text = AlertTextFormatter.format(message("Cafe", "Asha", 1, "x".repeat(3000), "ok"));

        assertThat(text).contains("\"" + "x".repeat(1500) + "…\"");
        assertThat(text).doesNotContain("x".repeat(1501));
    }

    @Test
    void aReviewOf1500CharactersIsNotCut() {
        String text = AlertTextFormatter.format(message("Cafe", "Asha", 1, "x".repeat(1500), "ok"));

        assertThat(text).contains("\"" + "x".repeat(1500) + "\"").doesNotContain("…");
    }

    @Test
    void aLongReplyIsCutTo1500CharactersWithAnEllipsis() {
        String text = AlertTextFormatter.format(message("Cafe", "Asha", 1, "Bad", "r".repeat(3000)));

        assertThat(text).endsWith("Suggested reply:\n" + "r".repeat(1500) + "…");
    }

    @Test
    void aReplyOf1500CharactersIsNotCut() {
        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 1, "Bad", "r".repeat(1500))))
                .endsWith("Suggested reply:\n" + "r".repeat(1500));
    }

    @Test
    void theCutNeverSplitsAnEmoji() {
        String review = "a".repeat(1499) + "😡" + "b".repeat(100);

        String text = AlertTextFormatter.format(message("Cafe", "Asha", 1, review, "ok"));

        assertThat(text).contains("\"" + "a".repeat(1499) + "…\"");
        assertThat(text).doesNotContain("\uD83D…");
    }

    @Test
    void anEmojiThatFitsIsKept() {
        String review = "a".repeat(1498) + "😡" + "b".repeat(100);

        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 1, review, "ok")))
                .contains("a".repeat(1498) + "😡…");
    }

    @Test
    void surroundingSpacesOfTheReviewAreTrimmed() {
        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 1, "  Bad food \n", "ok")))
                .contains("\n\n\"Bad food\"\n\n");
    }

    @Test
    void newLinesInsideTheReviewAreKept() {
        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 1, "Line one\nLine two", "ok")))
                .contains("\"Line one\nLine two\"");
    }

    @Test
    void quotesInsideTheReviewAreKept() {
        assertThat(AlertTextFormatter.format(message("Cafe", "Asha", 1, "He said \"no\"", "ok")))
                .contains("\"He said \"no\"\"");
    }

    @Test
    void specialCharactersInNamesStayIntact() {
        String reviewer = "<b>A&B_*[x]</b> `आशा` \\ 😀";

        String text = AlertTextFormatter.format(message("Biryani & Co. <Best>", reviewer, 2, "Bad", "ok"));

        assertThat(text).startsWith("New negative review: Biryani & Co. <Best>\n");
        assertThat(text).contains("Rating: 2/5 by " + reviewer + "\n");
    }

    @Test
    void blankReviewerNameBecomesUnknownReviewer() {
        for (String blank : new String[] {null, "", "  "}) {
            assertThat(AlertTextFormatter.format(message("Cafe", blank, 2, "Bad", "ok")))
                    .contains("Rating: 2/5 by Unknown reviewer\n");
        }
    }

    @Test
    void nullBusinessNameGivesAnEmptyName() {
        assertThat(AlertTextFormatter.format(message(null, "Asha", 2, "Bad", "ok")))
                .startsWith("New negative review: \nRating:");
    }

    @Test
    void longNamesAreCutTo100CharactersWithAnEllipsis() {
        String text = AlertTextFormatter.format(message("B".repeat(300), "R".repeat(300), 1, "Bad", "ok"));

        assertThat(text).startsWith("New negative review: " + "B".repeat(100) + "…\n");
        assertThat(text).contains("Rating: 1/5 by " + "R".repeat(100) + "…\n");
    }

    @Test
    void aNameOf100CharactersIsNotCut() {
        String text = AlertTextFormatter.format(message("B".repeat(100), "R".repeat(100), 1, "Bad", "ok"));

        assertThat(text).startsWith("New negative review: " + "B".repeat(100) + "\n");
    }

    @Test
    void theWorstCaseStaysUnderTheTelegramLimitOf4096() {
        String text = AlertTextFormatter.format(
                message("B".repeat(5000), "R".repeat(5000), 1, "x".repeat(5000), "r".repeat(5000)));

        assertThat(text.length()).isLessThan(4096);
    }
}
