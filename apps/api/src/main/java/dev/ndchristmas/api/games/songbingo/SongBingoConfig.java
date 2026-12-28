package dev.ndchristmas.api.games.songbingo;

import java.security.SecureRandom;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
class SongBingoConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    CardGenerator cardGenerator() {
        return new CardGenerator(new SecureRandom());
    }
}
