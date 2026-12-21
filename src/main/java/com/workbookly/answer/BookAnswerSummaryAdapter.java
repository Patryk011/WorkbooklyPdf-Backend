package com.workbookly.answer;

import com.workbookly.book.BookAnswerSummaryPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
public class BookAnswerSummaryAdapter implements BookAnswerSummaryPort {

    private final AnswerRepository answerRepository;

    public BookAnswerSummaryAdapter(AnswerRepository answerRepository) {
        this.answerRepository = answerRepository;
    }

    @Override
    public Map<UUID, Set<String>> findAnsweredFieldIdsByBookIds(UUID userId, Collection<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Set<String>> result = new HashMap<>();
        for (AnswerRepository.BookFieldPair pair : answerRepository.findAnsweredBookFieldPairs(userId, bookIds)) {
            result.computeIfAbsent(pair.bookId(), ignored -> new HashSet<>()).add(pair.fieldId());
        }
        return result;
    }

    @Override
    public Set<String> findAnsweredFieldIds(UUID userId, UUID bookId) {
        return new HashSet<>(answerRepository.findAnsweredFieldIds(userId, bookId));
    }
}
