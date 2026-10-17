package dev.elifian.avel.common.pack;

import java.util.List;

public final class AvelPackException extends Exception {
    private final List<String> problems;

    public AvelPackException(String message, List<String> problems) {
        super(message);
        this.problems = List.copyOf(problems);
    }

    public AvelPackException(String message, Throwable cause) {
        super(message, cause);
        this.problems = List.of(message);
    }

    public List<String> problems() {
        return this.problems;
    }
}
