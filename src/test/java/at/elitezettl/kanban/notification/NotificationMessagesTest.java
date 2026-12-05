package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Every language translates every text of a notification mail; a missing one would silently fall back to English.
 */
class NotificationMessagesTest {

    @ParameterizedTest
    @ValueSource(classes = { NotificationMessagesDe.class, NotificationMessagesFr.class, NotificationMessagesIt.class,
            NotificationMessagesEs.class, NotificationMessagesUk.class })
    void everyLanguageHasEveryKey(Class<?> language) {
        Set<String> translated = Arrays.stream(language.getDeclaredMethods()).map(Method::getName)
                .collect(Collectors.toSet());
        List<String> keys = Arrays.stream(NotificationMessages.class.getDeclaredMethods()).map(Method::getName)
                .toList();

        assertThat(translated).containsAll(keys);
    }
}
