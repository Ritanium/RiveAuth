package me.ritanium.riveauth.velocity;

import me.ritanium.riveauth.log.RiveLogger;
import org.slf4j.Logger;

public final class Slf4jLogger implements RiveLogger {
    private final Logger logger;
    private volatile boolean debug;

    public Slf4jLogger(Logger logger, boolean debug) {
        this.logger = logger;
        this.debug = debug;
    }

    @Override
    public void info(String message) {
        logger.info(message);
    }

    @Override
    public void warn(String message) {
        logger.warn(message);
    }

    @Override
    public void error(String message, Throwable throwable) {
        logger.error(message, throwable);
    }

    @Override
    public void debug(String message) {
        if (debug) {
            logger.info("[debug] {}", sanitize(message));
        }
    }

    @Override
    public boolean debugEnabled() {
        return debug;
    }

    @Override
    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    private static String sanitize(String message) {
        return message.replaceAll("(?i)(password|passwd|secret)=\\S+", "$1=***");
    }
}
