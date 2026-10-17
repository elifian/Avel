package dev.elifian.avel.common.runtime.control.override;

@FunctionalInterface
public interface AvelOverrideFilter {
    AvelOverrideFilter ACCEPT_ALL = (owner, target) -> true;

    boolean accepts(String owner, AvelOverrideTarget target);
}
