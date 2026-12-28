package dev.ndchristmas.api.games.songbingo;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Writes to the streams on the calling thread, so tests can read what was sent right away. */
@TestConfiguration
class InlineSending {

    @Bean
    @Primary
    SseDispatcher inlineDispatcher() {
        return Runnable::run;
    }
}
