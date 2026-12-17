package be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem;

/** Ends a request with a problem. */
public final class ProblemException extends RuntimeException {

  private final ProblemType type;
  private boolean variesOnAccept;

  public ProblemException(ProblemType type) {
    this(type, null);
  }

  /**
   * @param detail what the client can do about it, for the response; never from a data source
   */
  public ProblemException(ProblemType type, String detail) {
    super(detail, null, false, false);
    this.type = type;
  }

  /** Says that another {@code Accept} header could give another answer. */
  public ProblemException varyingOnAccept() {
    variesOnAccept = true;
    return this;
  }

  public ProblemType type() {
    return type;
  }

  boolean variesOnAccept() {
    return variesOnAccept;
  }
}
