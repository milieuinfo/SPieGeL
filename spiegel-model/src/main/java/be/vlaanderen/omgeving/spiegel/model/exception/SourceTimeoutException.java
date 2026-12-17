package be.vlaanderen.omgeving.spiegel.model.exception;

/** Thrown when a data source does not answer in time. */
public class SourceTimeoutException extends SourceFailedException {

  public SourceTimeoutException(String message) {
    super(message);
  }
}
