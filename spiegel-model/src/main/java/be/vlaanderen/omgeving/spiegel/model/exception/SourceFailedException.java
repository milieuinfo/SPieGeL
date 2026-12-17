package be.vlaanderen.omgeving.spiegel.model.exception;

/**
 * Thrown when a data source cannot be reached, refuses a query or gives an answer that cannot be
 * read.
 *
 * <p>Its message is for the log. It says which data source failed for which endpoint, and never
 * holds a query or a message of the data source. For the same reason it has no cause: the
 * exceptions of SPARQL clients quote the query. There is no stack trace, because it says nothing of
 * the failure.
 */
public class SourceFailedException extends RuntimeException {

  public SourceFailedException(String message) {
    super(message, null, false, false);
  }
}
