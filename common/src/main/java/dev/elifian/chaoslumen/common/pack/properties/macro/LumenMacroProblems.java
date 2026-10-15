package dev.elifian.chaoslumen.common.pack.properties.macro;

import java.util.List;

final class LumenMacroProblems {
    private static final String NO_LOCATION = "";

    private final List<String> messages;
    private String location = NO_LOCATION;

    LumenMacroProblems(List<String> messages) {
        this.messages = messages;
    }

    void setLocation(String location) {
        this.location = location;
    }

    void report(String message) {
        this.messages.add(locatedMessage(message));
    }

    private String locatedMessage(String message) {
        if (this.location.isEmpty()) {
            return message;
        }
        return this.location + ": " + message;
    }
}
