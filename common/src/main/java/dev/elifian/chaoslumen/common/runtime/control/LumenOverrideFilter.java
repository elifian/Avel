package dev.elifian.chaoslumen.common.runtime.control;

@FunctionalInterface
public interface LumenOverrideFilter {
    LumenOverrideFilter ACCEPT_ALL = (owner, target) -> true;

    boolean accepts(String owner, LumenOverrideTarget target);
}
