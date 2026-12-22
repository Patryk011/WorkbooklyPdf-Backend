package com.workbookly.book;

import com.workbookly.book.dto.BookConfig;
import com.workbookly.book.dto.Box;
import com.workbookly.book.dto.ConfigExercise;
import com.workbookly.book.dto.ConfigField;
import com.workbookly.book.dto.ConfigMedia;
import com.workbookly.book.dto.ConfigUnit;
import com.workbookly.book.dto.FieldOption;
import com.workbookly.book.dto.FieldType;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("BookConfigValidator")
class BookConfigValidatorTest {

    private final BookConfigValidator validator = new BookConfigValidator();

    @Test
    @DisplayName("Should accept valid config including optional exercise y coordinate")
    void shouldAcceptValidConfig() {
        ConfigField textField = new ConfigField(
                "u1-ex1-q1",
                FieldType.TEXT,
                new Box(0.1, 0.2, 0.3, 0.04),
                null,
                List.of("live"),
                "Present simple",
                null,
                null,
                false
        );
        ConfigField choiceField = new ConfigField(
                "u1-ex1-q2",
                FieldType.CHOICE,
                new Box(0.1, 0.3, 0.5, 0.04),
                List.of(new FieldOption("a", "some", null), new FieldOption("b", "any", null)),
                List.of("b"),
                null,
                null,
                null,
                null
        );
        ConfigExercise exercise = new ConfigExercise(
                "u1-ex1",
                1,
                0.15,
                "1",
                "Complete.",
                null,
                null,
                List.of("audio-1"),
                List.of(textField, choiceField)
        );
        BookConfig config = new BookConfig(
                1,
                new BookConfig.BookMeta("Everyday English", "1st", false),
                List.of(new ConfigMedia("audio-1", "audio", "1.01", "audio-1.mp3")),
                List.of(new ConfigUnit(1, "Unit 1", "unit-01.pdf", 4, 5, List.of(exercise)))
        );

        assertThatNoException().isThrownBy(() -> validator.validate(config));
    }

    @Test
    @DisplayName("Should reject exercise referencing unknown mediaId or invalid y")
    void shouldRejectInvalidMediaReferenceOrInvalidY() {
        ConfigField field = new ConfigField(
                "q1",
                FieldType.TEXT,
                new Box(0.1, 0.2, 0.3, 0.04),
                null,
                List.of("ok"),
                null,
                null,
                null,
                null
        );
        ConfigExercise badMediaEx = new ConfigExercise(
                "ex1",
                1,
                0.5,
                "1",
                "Listen.",
                null,
                null,
                List.of("missing-audio"),
                List.of(field)
        );
        BookConfig badMediaConfig = new BookConfig(
                1,
                new BookConfig.BookMeta("Book", null, null),
                List.of(),
                List.of(new ConfigUnit(1, "Unit 1", "u1.pdf", 1, 2, List.of(badMediaEx)))
        );

        assertThatThrownBy(() -> validator.validate(badMediaConfig))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.VALIDATION);

        ConfigExercise badYEx = new ConfigExercise(
                "ex1",
                1,
                1.5,
                "1",
                "Read.",
                null,
                null,
                null,
                List.of(field)
        );
        BookConfig badYConfig = new BookConfig(
                1,
                new BookConfig.BookMeta("Book", null, null),
                List.of(),
                List.of(new ConfigUnit(1, "Unit 1", "u1.pdf", 1, 2, List.of(badYEx)))
        );

        assertThatThrownBy(() -> validator.validate(badYConfig))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.VALIDATION);
    }

    @Test
    @DisplayName("Should reject choice field without options")
    void shouldRejectChoiceFieldWithoutOptions() {
        ConfigField choiceWithoutOptions = new ConfigField(
                "q1",
                FieldType.CHOICE,
                new Box(0.1, 0.2, 0.3, 0.04),
                List.of(),
                List.of("a"),
                null,
                null,
                null,
                null
        );
        ConfigExercise ex = new ConfigExercise("ex1", 1, null, "1", "Choose.", null, null, null, List.of(choiceWithoutOptions));
        BookConfig config = new BookConfig(
                1,
                new BookConfig.BookMeta("Book", null, null),
                List.of(),
                List.of(new ConfigUnit(1, "Unit 1", "u1.pdf", 1, 2, List.of(ex)))
        );

        assertThatThrownBy(() -> validator.validate(config))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.VALIDATION);
    }
}
