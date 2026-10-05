package dev.elifian.chaoslumen.common.pack;

import java.util.List;

public final class LumenPackException extends Exception {
    private final List<String> problems;

    public LumenPackException(String message, List<String> problems) {
        super(message);
        this.problems = List.copyOf(problems);
    }

    public LumenPackException(String message, Throwable cause) {
        super(message, cause);
        this.problems = List.of(message);
    }

    public List<String> problems() {
        return this.problems;
    }
}
