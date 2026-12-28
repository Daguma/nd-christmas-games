package dev.ndchristmas.api.games.songbingo;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SongBingoConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
