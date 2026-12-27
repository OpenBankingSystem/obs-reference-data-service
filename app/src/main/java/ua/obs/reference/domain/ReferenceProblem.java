package ua.obs.reference.domain;

/** Stable failure code without request content. */
public final class ReferenceProblem extends RuntimeException {
    public enum Kind { INVALID, NOT_FOUND, CONFLICT, SOURCE_UNAVAILABLE, REJECTED }
    private final Kind kind;
    public ReferenceProblem(Kind kind, String code) { super(code); this.kind = kind; }
    public Kind kind() { return kind; }
    public String code() { return getMessage(); }
    public static ReferenceProblem invalid(String code) { return new ReferenceProblem(Kind.INVALID, code); }
}
