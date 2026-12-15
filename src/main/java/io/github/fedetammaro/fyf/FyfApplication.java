package io.github.fedetammaro.fyf;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * FYF - Fool Your Friends.
 * <p>
 * Web conversion of the original Telegram bot: same game engine (see
 * {@link io.github.fedetammaro.fyf.engine.GameEngine}), but served over REST +
 * WebSocket instead of private Telegram chats.
 */
@SpringBootApplication
public class FyfApplication {

    public static void main(String[] args) {
        SpringApplication.run(FyfApplication.class, args);
    }
}
