package me.ritanium.riveauth.api.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class AuthEventBus {
    private final List<Consumer<RiveAuthEvent>> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(Consumer<RiveAuthEvent> listener) {
        listeners.add(listener);
    }

    public void publish(RiveAuthEvent event) {
        for (Consumer<RiveAuthEvent> listener : listeners) {
            listener.accept(event);
        }
    }
}
