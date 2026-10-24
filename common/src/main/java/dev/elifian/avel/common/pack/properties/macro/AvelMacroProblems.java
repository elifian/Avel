package dev.elifian.avel.common.pack.properties.macro;

import java.util.List;

final class AvelMacroProblems {
    private static final String NO_LOCATION = "";

    private final List<String> messages;
    private String location = NO_LOCATION;

    AvelMacroProblems(List<String> messages) {
        this.messages = messages;
    }

    void setLocation(String location) {
        this.location = location;
    }

    int count() {
        return this.messages.size();
    }

    void report(String message) {
        this.messages.add(locatedMessage(message));
    }

    private String locatedMessage(String message) {
        if (this.location.isEmpty()) return message;
        return this.location + ": " + message;
    }
}
