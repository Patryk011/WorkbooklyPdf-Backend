package com.workbookly.book;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface BookAnswerSummaryPort {

    Map<UUID, Set<String>> findAnsweredFieldIdsByBookIds(UUID userId, Collection<UUID> bookIds);

    Set<String> findAnsweredFieldIds(UUID userId, UUID bookId);
}
