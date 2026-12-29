package dev.ndchristmas.api.games.songbingo;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.concurrent.ScheduledFuture;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
class SongBingoConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    DelayedTasks delayedTasks(TaskScheduler scheduler, Clock clock) {
        return (delay, task) -> {
            ScheduledFuture<?> scheduled = scheduler.schedule(task, clock.instant().plus(delay));
            return () -> scheduled.cancel(false);
        };
    }

    @Bean
    CardGenerator cardGenerator() {
        return new CardGenerator(new SecureRandom());
    }
}
