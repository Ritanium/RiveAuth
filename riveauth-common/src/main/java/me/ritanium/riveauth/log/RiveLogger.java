package me.ritanium.riveauth.log;

public interface RiveLogger {
    void info(String message);

    void warn(String message);

    void error(String message, Throwable throwable);

    void debug(String message);

    boolean debugEnabled();

    void setDebug(boolean debug);
}
