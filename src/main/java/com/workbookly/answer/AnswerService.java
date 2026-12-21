package com.workbookly.answer;

import com.workbookly.answer.dto.AnswerDto;
import com.workbookly.answer.dto.AnswersBackupDto;
import com.workbookly.answer.dto.CheckScoreDto;
import com.workbookly.answer.dto.ExerciseCheckResponse;
import com.workbookly.answer.dto.FieldExplanationResponse;
import com.workbookly.answer.dto.SaveAnswersRequest;
import com.workbookly.answer.dto.SaveAnswersResponse;
import com.workbookly.answer.dto.UnitAnswersResponse;
import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.book.Book;
import com.workbookly.book.BookService;
import com.workbookly.book.dto.BookConfig;
import com.workbookly.book.dto.ConfigExercise;
import com.workbookly.book.dto.ConfigField;
import com.workbookly.book.dto.ConfigUnit;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.user.AppUser;
import com.workbookly.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AnswerService {

    private static final Logger log = LoggerFactory.getLogger(AnswerService.class);
    private static final int SUPPORTED_BACKUP_SCHEMA_VERSION = 1;

    private final BookService bookService;
    private final AnswerRepository answerRepository;
    private final ExerciseCheckRepository exerciseCheckRepository;
    private final AppUserRepository userRepository;
    private final AnswerEvaluator answerEvaluator;
    private final Clock clock;

    public AnswerService(
            BookService bookService,
            AnswerRepository answerRepository,
            ExerciseCheckRepository exerciseCheckRepository,
            AppUserRepository userRepository,
            AnswerEvaluator answerEvaluator,
            Clock clock
    ) {
        this.bookService = bookService;
        this.answerRepository = answerRepository;
        this.exerciseCheckRepository = exerciseCheckRepository;
        this.userRepository = userRepository;
        this.answerEvaluator = answerEvaluator;
        this.clock = clock;
    }

    public UnitAnswersResponse getUnitAnswers(AuthenticatedUser currentUser, UUID bookId, int unitNumber) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfig config = bookService.getActiveConfig(book);
        ConfigUnit unit = config.units().stream()
                .filter(u -> u.number() == unitNumber)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Unit not found: " + unitNumber));

        List<String> unitFieldIds = new ArrayList<>();
        List<String> unitExerciseIds = new ArrayList<>();
        for (ConfigExercise exercise : unit.exercises()) {
            unitExerciseIds.add(exercise.id());
            for (ConfigField field : exercise.fields()) {
                unitFieldIds.add(field.id());
            }
        }

        Map<String, Answer> answersByField = new HashMap<>();
        if (!unitFieldIds.isEmpty()) {
            for (Answer answer : answerRepository.findByUserIdAndBookIdAndFieldIdIn(
                    currentUser.id(), book.getId(), unitFieldIds
            )) {
                answersByField.put(answer.getFieldId(), answer);
            }
        }

        List<AnswerDto> answerDtos = new ArrayList<>();
        for (String fieldId : unitFieldIds) {
            Answer answer = answersByField.get(fieldId);
            if (answer != null) {
                answerDtos.add(AnswerDto.from(answer));
            }
        }

        Map<String, List<ExerciseCheckEntity>> checksByExercise = new HashMap<>();
        if (!unitExerciseIds.isEmpty()) {
            for (ExerciseCheckEntity check : exerciseCheckRepository
                    .findByUserIdAndBookIdAndExerciseIdInOrderByCheckedAtDesc(
                            currentUser.id(), book.getId(), unitExerciseIds
                    )) {
                checksByExercise.computeIfAbsent(check.getExerciseId(), ignored -> new ArrayList<>()).add(check);
            }
        }

        List<ExerciseCheckResponse> activeChecks = new ArrayList<>();
        for (ConfigExercise exercise : unit.exercises()) {
            List<ExerciseCheckEntity> history = checksByExercise.get(exercise.id());
            if (history == null || history.isEmpty()) {
                continue;
            }
            ExerciseCheckEntity latest = history.getFirst();
            if (hasAnswerChangedSinceCheck(exercise, answersByField, latest.getCheckedAt())) {
                continue;
            }
            CheckScoreDto previous = history.size() > 1 ? CheckScoreDto.from(history.get(1)) : null;
            List<AnswerDto> results = buildStoredCheckResults(exercise, answersByField);
            activeChecks.add(new ExerciseCheckResponse(
                    exercise.id(),
                    latest.getScore(),
                    latest.getMaxScore(),
                    latest.getCheckedAt(),
                    previous,
                    results
            ));
        }

        return new UnitAnswersResponse(answerDtos, activeChecks);
    }

    @Transactional
    public SaveAnswersResponse saveAnswers(
            AuthenticatedUser currentUser,
            UUID bookId,
            SaveAnswersRequest request
    ) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfig config = bookService.getActiveConfig(book);
        Set<String> validFieldIds = collectAllFieldIds(config);

        Map<String, String> deduplicatedInputs = new LinkedHashMap<>();
        for (SaveAnswersRequest.AnswerInput input : request.answers()) {
            if (!validFieldIds.contains(input.fieldId())) {
                throw ApiException.validation("Unknown fieldId in book config: " + input.fieldId());
            }
            deduplicatedInputs.put(input.fieldId(), input.value());
        }

        Instant now = Instant.now(clock);
        if (deduplicatedInputs.isEmpty()) {
            return new SaveAnswersResponse(now);
        }

        Map<String, Answer> existingByField = new HashMap<>();
        for (Answer existing : answerRepository.findByUserIdAndBookIdAndFieldIdIn(
                currentUser.id(), book.getId(), deduplicatedInputs.keySet()
        )) {
            existingByField.put(existing.getFieldId(), existing);
        }

        AppUser userRef = userRepository.getReferenceById(currentUser.id());
        List<Answer> toSave = new ArrayList<>();
        for (Map.Entry<String, String> entry : deduplicatedInputs.entrySet()) {
            Answer existing = existingByField.get(entry.getKey());
            if (existing != null) {
                existing.updateValue(entry.getValue(), now);
                toSave.add(existing);
            } else {
                toSave.add(new Answer(
                        UUID.randomUUID(),
                        userRef,
                        book,
                        entry.getKey(),
                        entry.getValue(),
                        null,
                        now
                ));
            }
        }
        answerRepository.saveAll(toSave);
        return new SaveAnswersResponse(now);
    }

    @Transactional
    public ExerciseCheckResponse checkExercise(
            AuthenticatedUser currentUser,
            UUID bookId,
            String exerciseId
    ) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfig config = bookService.getActiveConfig(book);
        ConfigExercise exercise = findExercise(config, exerciseId);

        List<ConfigField> checkableFields = exercise.fields().stream()
                .filter(ConfigField::checkable)
                .toList();
        List<String> checkableIds = checkableFields.stream().map(ConfigField::id).toList();

        Map<String, Answer> existingAnswers = new HashMap<>();
        if (!checkableIds.isEmpty()) {
            for (Answer answer : answerRepository.findByUserIdAndBookIdAndFieldIdIn(
                    currentUser.id(), book.getId(), checkableIds
            )) {
                existingAnswers.put(answer.getFieldId(), answer);
            }
        }

        List<ExerciseCheckEntity> priorHistory = exerciseCheckRepository
                .findByUserIdAndBookIdAndExerciseIdOrderByCheckedAtDesc(
                        currentUser.id(), book.getId(), exerciseId
                );
        CheckScoreDto previous = priorHistory.isEmpty() ? null : CheckScoreDto.from(priorHistory.getFirst());

        Instant checkedAt = Instant.now(clock);
        int score = 0;
        int maxScore = checkableFields.size();
        List<AnswerDto> results = new ArrayList<>(maxScore);
        List<Answer> updatedAnswers = new ArrayList<>();

        for (ConfigField field : checkableFields) {
            Answer saved = existingAnswers.get(field.id());
            String userValue = saved != null ? saved.getAnswerValue() : "";
            boolean correct = answerEvaluator.evaluate(userValue, field);
            if (correct) {
                score++;
            }
            if (saved != null) {
                saved.markChecked(correct, checkedAt);
                updatedAnswers.add(saved);
            }
            results.add(new AnswerDto(field.id(), userValue, correct));
        }

        if (!updatedAnswers.isEmpty()) {
            answerRepository.saveAll(updatedAnswers);
        }

        AppUser userRef = userRepository.getReferenceById(currentUser.id());
        ExerciseCheckEntity savedCheck = exerciseCheckRepository.save(new ExerciseCheckEntity(
                UUID.randomUUID(),
                userRef,
                book,
                exerciseId,
                score,
                maxScore,
                checkedAt
        ));

        log.atInfo()
                .addKeyValue("bookId", bookId)
                .addKeyValue("exerciseId", exerciseId)
                .addKeyValue("score", score)
                .addKeyValue("maxScore", maxScore)
                .log("Exercise checked");

        return new ExerciseCheckResponse(
                exerciseId,
                savedCheck.getScore(),
                savedCheck.getMaxScore(),
                savedCheck.getCheckedAt(),
                previous,
                results
        );
    }

    public List<FieldExplanationResponse> getExplanations(
            AuthenticatedUser currentUser,
            UUID bookId,
            String exerciseId
    ) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfig config = bookService.getActiveConfig(book);
        ConfigExercise exercise = findExercise(config, exerciseId);

        if (!exerciseCheckRepository.existsByUserIdAndBookIdAndExerciseId(
                currentUser.id(), book.getId(), exerciseId
        )) {
            throw ApiException.conflict(
                    ProblemCode.NOT_CHECKED,
                    "Exercise must be checked at least once before viewing explanations"
            );
        }

        return exercise.fields().stream()
                .filter(ConfigField::checkable)
                .map(field -> new FieldExplanationResponse(
                        field.id(),
                        field.answers() != null ? field.answers() : List.of(),
                        field.explanation()
                ))
                .toList();
    }

    public AnswersBackupDto exportAnswers(AuthenticatedUser currentUser, UUID bookId) {
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        List<AnswerDto> answers = answerRepository
                .findByUserIdAndBookIdOrderByFieldIdAsc(currentUser.id(), book.getId())
                .stream()
                .map(AnswerDto::from)
                .toList();
        List<CheckScoreDto> checks = exerciseCheckRepository
                .findByUserIdAndBookIdOrderByCheckedAtAsc(currentUser.id(), book.getId())
                .stream()
                .map(CheckScoreDto::from)
                .toList();
        return new AnswersBackupDto(
                SUPPORTED_BACKUP_SCHEMA_VERSION,
                book.getTitle(),
                Instant.now(clock),
                answers,
                checks
        );
    }

    @Transactional
    public void importAnswers(
            AuthenticatedUser currentUser,
            UUID bookId,
            AnswersBackupDto backup
    ) {
        if (backup.schemaVersion() == null || backup.schemaVersion() != SUPPORTED_BACKUP_SCHEMA_VERSION) {
            throw ApiException.validation("Unsupported backup schemaVersion: must be 1");
        }
        Book book = bookService.getOwnedBook(currentUser.id(), bookId);
        BookConfig config = bookService.getActiveConfig(book);
        Set<String> validFieldIds = collectAllFieldIds(config);
        Set<String> validExerciseIds = collectAllExerciseIds(config);

        answerRepository.deleteByUserIdAndBookId(currentUser.id(), book.getId());
        exerciseCheckRepository.deleteByUserIdAndBookId(currentUser.id(), book.getId());

        AppUser userRef = userRepository.getReferenceById(currentUser.id());
        Instant now = Instant.now(clock);

        Map<String, AnswerDto> deduplicatedAnswers = new LinkedHashMap<>();
        for (AnswerDto dto : backup.answers()) {
            if (validFieldIds.contains(dto.fieldId())) {
                deduplicatedAnswers.put(dto.fieldId(), dto);
            }
        }
        List<Answer> answersToInsert = deduplicatedAnswers.values().stream()
                .map(dto -> new Answer(
                        UUID.randomUUID(),
                        userRef,
                        book,
                        dto.fieldId(),
                        dto.value(),
                        dto.isCorrect(),
                        now
                ))
                .toList();
        answerRepository.saveAll(answersToInsert);

        List<ExerciseCheckEntity> checksToInsert = backup.checks().stream()
                .filter(dto -> validExerciseIds.contains(dto.exerciseId()))
                .map(dto -> new ExerciseCheckEntity(
                        UUID.randomUUID(),
                        userRef,
                        book,
                        dto.exerciseId(),
                        dto.score(),
                        dto.maxScore(),
                        dto.checkedAt()
                ))
                .toList();
        exerciseCheckRepository.saveAll(checksToInsert);

        log.atInfo()
                .addKeyValue("bookId", bookId)
                .addKeyValue("importedAnswers", answersToInsert.size())
                .addKeyValue("importedChecks", checksToInsert.size())
                .log("Answers backup imported");
    }

    private boolean hasAnswerChangedSinceCheck(
            ConfigExercise exercise,
            Map<String, Answer> answersByField,
            Instant latestCheckedAt
    ) {
        for (ConfigField field : exercise.fields()) {
            if (!field.checkable()) {
                continue;
            }
            Answer answer = answersByField.get(field.id());
            if (answer != null && (answer.getIsCorrect() == null || answer.getUpdatedAt().isAfter(latestCheckedAt))) {
                return true;
            }
        }
        return false;
    }

    private List<AnswerDto> buildStoredCheckResults(
            ConfigExercise exercise,
            Map<String, Answer> answersByField
    ) {
        List<AnswerDto> results = new ArrayList<>();
        for (ConfigField field : exercise.fields()) {
            if (!field.checkable()) {
                continue;
            }
            Answer saved = answersByField.get(field.id());
            if (saved != null) {
                results.add(new AnswerDto(
                        field.id(),
                        saved.getAnswerValue(),
                        saved.getIsCorrect() != null ? saved.getIsCorrect() : false
                ));
            } else {
                results.add(new AnswerDto(field.id(), "", false));
            }
        }
        return results;
    }

    private ConfigExercise findExercise(BookConfig config, String exerciseId) {
        for (ConfigUnit unit : config.units()) {
            for (ConfigExercise exercise : unit.exercises()) {
                if (exercise.id().equals(exerciseId)) {
                    return exercise;
                }
            }
        }
        throw ApiException.notFound("Exercise not found: " + exerciseId);
    }

    private Set<String> collectAllFieldIds(BookConfig config) {
        Set<String> ids = new HashSet<>();
        for (ConfigUnit unit : config.units()) {
            for (ConfigExercise exercise : unit.exercises()) {
                for (ConfigField field : exercise.fields()) {
                    ids.add(field.id());
                }
            }
        }
        return ids;
    }

    private Set<String> collectAllExerciseIds(BookConfig config) {
        Set<String> ids = new HashSet<>();
        for (ConfigUnit unit : config.units()) {
            for (ConfigExercise exercise : unit.exercises()) {
                ids.add(exercise.id());
            }
        }
        return ids;
    }
}
