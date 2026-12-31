package me.ritanium.riveauth.log;

import java.util.logging.Level;
import java.util.logging.Logger;

public final class JulLogger implements RiveLogger {
    private final Logger logger;
    private volatile boolean debug;

    public JulLogger(Logger logger, boolean debug) {
        this.logger = logger;
        this.debug = debug;
    }

    @Override
    public void info(String message) {
        logger.info(message);
    }

    @Override
    public void warn(String message) {
        logger.warning(message);
    }

    @Override
    public void error(String message, Throwable throwable) {
        logger.log(Level.SEVERE, message, throwable);
    }

    @Override
    public void debug(String message) {
        if (debug) {
            logger.info("[debug] " + message);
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
}
