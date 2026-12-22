package com.workbookly.answer;

import com.workbookly.book.dto.Box;
import com.workbookly.book.dto.ConfigField;
import com.workbookly.book.dto.FieldType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnswerEvaluator")
class AnswerEvaluatorTest {

    private final AnswerEvaluator evaluator = new AnswerEvaluator();
    private static final Box BOX = new Box(0.1, 0.1, 0.2, 0.03);

    private ConfigField textField(List<String> answers, boolean caseSensitive) {
        return new ConfigField("q1", FieldType.TEXT, BOX, null, answers, null, null, null, caseSensitive);
    }

    @ParameterizedTest
    @CsvSource({
            "'  live  ', 'live', true",
            "'LIVE.', 'live', true",
            "'didn’t use to like!', 'didn''t use to like', true",
            "'\"quiet\"', 'quiet', true",
            "'do not know', 'don''t know', true",
            "'don''t know', 'do not know', true",
            "'can''t swim', 'cannot swim', true",
            "'can not swim', 'can''t swim', true",
            "'he''s sleeping', 'he is sleeping', true",
            "'he has sleeping', 'he is sleeping', false",
            "'''s sleeping', 'is sleeping', true",
            "'''d never seen', 'had never seen', true",
            "'Tom is car', 'Tom''s car', false",
            "'Tom’s car', 'Tom''s car', true",
            "'So, what will you bring?', 'So, what will you bring?', true",
            "'so what will you bring', 'So, what will you bring?', true",
            "'1, 2', '1, 2', true",
            "'7,000', '7,000', true"
    })
    @DisplayName("Should normalize whitespace, typography, punctuation, and English contractions")
    void shouldNormalizeAndMatchContractions(String userValue, String expected, boolean shouldMatch) {
        ConfigField field = textField(List.of(expected), false);

        assertThat(evaluator.evaluate(userValue, field)).isEqualTo(shouldMatch);
    }

    @Test
    @DisplayName("Should expand optional parenthesized words like (that) and slash alternatives like a/an")
    void shouldSupportParenthesesAndSlashNotation() {
        ConfigField optionalThat = textField(List.of("said (that) he didn't know"), false);
        assertThat(evaluator.evaluate("said that he didn't know", optionalThat)).isTrue();
        assertThat(evaluator.evaluate("said he did not know.", optionalThat)).isTrue();
        assertThat(evaluator.evaluate("said what he didn't know", optionalThat)).isFalse();

        ConfigField slashArticle = textField(List.of("a/an umbrella"), false);
        assertThat(evaluator.evaluate("an umbrella", slashArticle)).isTrue();
        assertThat(evaluator.evaluate("a umbrella", slashArticle)).isTrue();
        assertThat(evaluator.evaluate("the umbrella", slashArticle)).isFalse();
    }

    @Test
    @DisplayName("Should enforce case sensitivity when caseSensitive is true")
    void shouldRespectCaseSensitiveFlag() {
        ConfigField sensitive = textField(List.of("London", "Don't panic"), true);

        assertThat(evaluator.evaluate("London", sensitive)).isTrue();
        assertThat(evaluator.evaluate("london", sensitive)).isFalse();
        assertThat(evaluator.evaluate("Do not panic", sensitive)).isTrue();
        assertThat(evaluator.evaluate("do not panic", sensitive)).isFalse();
    }

    @Test
    @DisplayName("Should reject blank answers and handle choice/match fields")
    void shouldHandleBlankAndChoiceOrMatchFields() {
        ConfigField matchField = new ConfigField("m1", FieldType.MATCH, BOX, null, List.of("T"), null, null, null, false);
        assertThat(evaluator.evaluate("t", matchField)).isTrue();
        assertThat(evaluator.evaluate("F", matchField)).isFalse();
        assertThat(evaluator.evaluate("   ", matchField)).isFalse();
    }
}
