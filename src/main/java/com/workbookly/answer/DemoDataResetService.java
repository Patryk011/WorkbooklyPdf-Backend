package com.workbookly.answer;

import com.workbookly.auth.DemoDataResetter;
import com.workbookly.book.BookRepository;
import com.workbookly.book.DemoBookSeeder;
import com.workbookly.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class DemoDataResetService implements DemoDataResetter {

    private static final Logger log = LoggerFactory.getLogger(DemoDataResetService.class);

    private final AnswerRepository answerRepository;
    private final ExerciseCheckRepository exerciseCheckRepository;
    private final BookRepository bookRepository;
    private final DemoBookSeeder demoBookSeeder;
    private final StorageProperties storageProperties;

    public DemoDataResetService(
            AnswerRepository answerRepository,
            ExerciseCheckRepository exerciseCheckRepository,
            BookRepository bookRepository,
            DemoBookSeeder demoBookSeeder,
            StorageProperties storageProperties
    ) {
        this.answerRepository = answerRepository;
        this.exerciseCheckRepository = exerciseCheckRepository;
        this.bookRepository = bookRepository;
        this.demoBookSeeder = demoBookSeeder;
        this.storageProperties = storageProperties;
    }

    @Override
    @Transactional
    public void resetDemoUserData(UUID demoUserId) {
        answerRepository.deleteByUserId(demoUserId);
        exerciseCheckRepository.deleteByUserId(demoUserId);
        bookRepository.clearPositionsByOwnerId(demoUserId);
        demoBookSeeder.seedFromDirectoryIfPresent(storageProperties.demoBookDir());
        log.atInfo().addKeyValue("demoUserId", demoUserId).log("Demo user answers, checks, and positions reset");
    }
}
