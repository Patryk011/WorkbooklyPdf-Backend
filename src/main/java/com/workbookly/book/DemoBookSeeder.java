package com.workbookly.book;

import com.workbookly.storage.StorageProperties;
import com.workbookly.user.AppUser;
import com.workbookly.user.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

@Component
@Order(2)
public class DemoBookSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoBookSeeder.class);

    private final StorageProperties storageProperties;
    private final UserService userService;
    private final BookRepository bookRepository;
    private final BookService bookService;

    public DemoBookSeeder(
            StorageProperties storageProperties,
            UserService userService,
            BookRepository bookRepository,
            BookService bookService
    ) {
        this.storageProperties = storageProperties;
        this.userService = userService;
        this.bookRepository = bookRepository;
        this.bookService = bookService;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedFromDirectoryIfPresent(storageProperties.demoBookDir());
    }

    public boolean seedFromDirectoryIfPresent(Path demoDir) {
        if (demoDir == null) {
            return false;
        }
        Path normalized = demoDir.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized) || !Files.isRegularFile(normalized.resolve("config.json"))) {
            return false;
        }
        AppUser demoUser = userService.ensureDemoUser();
        if (bookRepository.existsByOwnerId(demoUser.getId())) {
            return false;
        }
        bookService.createBookFromDirectory(demoUser, normalized, true);
        log.atInfo()
                .addKeyValue("userId", demoUser.getId())
                .addKeyValue("sourceDir", normalized.toString())
                .log("Demo book seeded");
        return true;
    }
}
