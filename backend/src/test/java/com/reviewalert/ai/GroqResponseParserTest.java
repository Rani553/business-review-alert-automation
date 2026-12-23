package com.reviewalert.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GroqResponseParserTest {

    private static String json(String score, String reply) {
        return "{\"severity_score\": " + score + ", \"suggested_reply\": " + reply + "}";
    }

    private static String failureReason(String content) {
        Throwable thrown = catchThrowable(() -> GroqResponseParser.parseAnswer(content));
        assertThat(thrown).isInstanceOf(GroqResponseException.class);
        return thrown.getMessage();
    }

    // --- the model's own answer ---

    @Test
    void goodJsonGivesScoreAndReply() {
        ReviewAnalysis analysis = GroqResponseParser.parseAnswer(json("8", "\"We are sorry.\""));

        assertThat(analysis).isEqualTo(new ReviewAnalysis(8, "We are sorry.", false));
    }

    @Test
    void jsonInsideCodeFencesParses() {
        String fenced = "```json\n" + json("7", "\"Sorry about that.\"") + "\n```";

        assertThat(GroqResponseParser.parseAnswer(fenced)).isEqualTo(new ReviewAnalysis(7, "Sorry about that.", false));
    }

    @Test
    void jsonInsideCodeFencesWithoutALanguageParses() {
        String fenced = "```\n" + json("4", "\"Thanks.\"") + "\n```";

        assertThat(GroqResponseParser.parseAnswer(fenced).severityScore()).isEqualTo(4);
    }

    @Test
    void textBeforeAndAfterTheJsonIsIgnored() {
        String wrapped = "Sure! Here is the answer:\n" + json("3", "\"Fine.\"") + "\nHope that helps.";

        assertThat(GroqResponseParser.parseAnswer(wrapped)).isEqualTo(new ReviewAnalysis(3, "Fine.", false));
    }

    @Test
    void braceInsideTheReplyTextDoesNotBreakIt() {
        ReviewAnalysis analysis = GroqResponseParser.parseAnswer(json("5", "\"Use code {A} please.\""));

        assertThat(analysis.suggestedReply()).isEqualTo("Use code {A} please.");
    }

    @ParameterizedTest
    @CsvSource({"15,10", "11,10", "10,10", "1,1", "0,1", "-4,1", "7.9,7", "10.9,10", "0.5,1", "1e20,10", "-1e20,1"})
    void scoreIsClampedToOneToTen(String given, int expected) {
        assertThat(GroqResponseParser.parseAnswer(json(given, "\"ok\"")).severityScore()).isEqualTo(expected);
    }

    @Test
    void aHugeIntegerScoreIsClampedNotWrapped() {
        assertThat(GroqResponseParser.parseAnswer(json("4294967306", "\"ok\"")).severityScore()).isEqualTo(10);
    }

    @Test
    void replyIsTrimmed() {
        assertThat(GroqResponseParser.parseAnswer(json("5", "\"  \\n Hello there \\n \"")).suggestedReply())
                .isEqualTo("Hello there");
    }

    @Test
    void replyIsCutTo600Characters() {
        String reply = GroqResponseParser.parseAnswer(json("5", "\"" + "r".repeat(700) + "\"")).suggestedReply();

        assertThat(reply).hasSize(600).isEqualTo("r".repeat(600));
    }

    @Test
    void replyOf600CharactersIsNotCut() {
        assertThat(GroqResponseParser.parseAnswer(json("5", "\"" + "r".repeat(600) + "\"")).suggestedReply())
                .hasSize(600);
    }

    @Test
    void theReplyCutNeverSplitsAnEmoji() {
        String reply = "a".repeat(599) + "😡" + "b".repeat(50);

        assertThat(GroqResponseParser.parseAnswer(json("5", "\"" + reply + "\"")).suggestedReply())
                .isEqualTo("a".repeat(599));
    }

    @Test
    void invalidJsonIsRejected() {
        assertThat(failureReason("{\"severity_score\": 5, \"suggested_reply\": ")).isEqualTo("invalid JSON");
        assertThat(failureReason("{not json}")).isEqualTo("invalid JSON");
    }

    @Test
    void textWithoutBracesIsRejected() {
        assertThat(failureReason("I am sorry, I cannot help.")).isEqualTo("invalid JSON");
    }

    @Test
    void emptyOrNullAnswerIsRejected() {
        for (String empty : new String[] {null, "", "  \n"}) {
            assertThat(failureReason(empty)).isEqualTo("empty answer");
        }
    }

    @Test
    void jsonArrayIsRejected() {
        assertThat(failureReason("[1, 2, 3]")).isEqualTo("invalid JSON");
        assertThat(failureReason("[{\"severity_score\": 5}]")).isEqualTo("missing suggested_reply");
    }

    @Test
    void missingReplyIsRejected() {
        assertThat(failureReason("{\"severity_score\": 5}")).isEqualTo("missing suggested_reply");
    }

    @Test
    void missingScoreIsRejected() {
        assertThat(failureReason("{\"suggested_reply\": \"Hello\"}")).isEqualTo("missing severity_score");
    }

    @Test
    void blankOrNullReplyCountsAsMissing() {
        assertThat(failureReason(json("5", "\"\""))).isEqualTo("missing suggested_reply");
        assertThat(failureReason(json("5", "\"   \\n\""))).isEqualTo("missing suggested_reply");
        assertThat(failureReason(json("5", "null"))).isEqualTo("missing suggested_reply");
    }

    @Test
    void replyThatIsNotAStringIsRejected() {
        assertThat(failureReason(json("5", "42"))).isEqualTo("missing suggested_reply");
        assertThat(failureReason(json("5", "[\"a\"]"))).isEqualTo("missing suggested_reply");
        assertThat(failureReason(json("5", "{\"a\": 1}"))).isEqualTo("missing suggested_reply");
    }

    @Test
    void scoreThatIsNotANumberIsRejected() {
        assertThat(failureReason(json("\"8\"", "\"ok\""))).isEqualTo("missing severity_score");
        assertThat(failureReason(json("null", "\"ok\""))).isEqualTo("missing severity_score");
        assertThat(failureReason(json("true", "\"ok\""))).isEqualTo("missing severity_score");
        assertThat(failureReason(json("[8]", "\"ok\""))).isEqualTo("missing severity_score");
    }

    @Test
    void theFailureMessageNeverContainsTheAnswerText() {
        String secret = "SECRET-REVIEW-TEXT";

        assertThat(failureReason("{\"suggested_reply\": \"" + secret + "\"}")).doesNotContain(secret);
        assertThat(failureReason("{\"x\": \"" + secret + "\" ")).doesNotContain(secret);
        assertThat(failureReason(secret)).doesNotContain(secret);
    }

    // --- the whole HTTP body ---

    private static String completion(String content) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":" + content + "}}]}";
    }

    private static String completionFailureReason(String body) {
        Throwable thrown = catchThrowable(() -> GroqResponseParser.parseCompletion(body));
        assertThat(thrown).isInstanceOf(GroqResponseException.class);
        return thrown.getMessage();
    }

    @Test
    void completionBodyIsReadFromTheFirstChoice() {
        String answer = json("6", "\"Sorry.\"").replace("\"", "\\\"");

        ReviewAnalysis analysis = GroqResponseParser.parseCompletion(completion("\"" + answer + "\""));

        assertThat(analysis).isEqualTo(new ReviewAnalysis(6, "Sorry.", false));
    }

    @Test
    void emptyChoicesAreRejected() {
        assertThat(completionFailureReason("{\"choices\":[]}")).isEqualTo("no answer in response");
        assertThat(completionFailureReason("{}")).isEqualTo("no answer in response");
        assertThat(completionFailureReason("{\"choices\":null}")).isEqualTo("no answer in response");
    }

    @Test
    void nullOrMissingContentIsRejected() {
        assertThat(completionFailureReason(completion("null"))).isEqualTo("no answer in response");
        assertThat(completionFailureReason("{\"choices\":[{\"message\":{}}]}")).isEqualTo("no answer in response");
        assertThat(completionFailureReason("{\"choices\":[{}]}")).isEqualTo("no answer in response");
    }

    @Test
    void contentThatIsNotTextIsRejected() {
        assertThat(completionFailureReason(completion("42"))).isEqualTo("no answer in response");
        assertThat(completionFailureReason(completion("[]"))).isEqualTo("no answer in response");
    }

    @Test
    void bodyThatIsNotAJsonObjectIsRejected() {
        assertThat(completionFailureReason("[]")).isEqualTo("unexpected response");
        assertThat(completionFailureReason("\"text\"")).isEqualTo("unexpected response");
        assertThat(completionFailureReason("<html>Bad gateway</html>")).isEqualTo("invalid JSON");
        assertThat(completionFailureReason("")).isEqualTo("empty response");
        assertThat(completionFailureReason(null)).isEqualTo("empty response");
    }

    @Test
    void badAnswerInsideAGoodBodyKeepsItsReason() {
        assertThat(completionFailureReason(completion("\"just words\""))).isEqualTo("invalid JSON");
    }
}
