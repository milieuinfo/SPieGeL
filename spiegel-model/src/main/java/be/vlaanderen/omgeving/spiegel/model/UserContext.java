package be.vlaanderen.omgeving.spiegel.model;

import java.util.Objects;
import java.util.Set;

/**
 * Represents the identity and authorization context of the user performing a request.
 *
 * <p>A {@code UserContext} carries the {@linkplain #username() username} and the {@linkplain
 * #roles() roles} assigned to that user. Outbound port adapters (e.g. repositories querying a
 * SPARQL endpoint or Virtuoso) use this information to determine and enforce the appropriate access
 * rights when resolving or filtering a {@link SpResource}.
 *
 * @param username the identifier of the authenticated user, or empty; never {@code null}
 * @param roles the set of roles granted to the user, used to determine access rights; never {@code
 *     null}, but may be empty
 */
public record UserContext(String username, Set<String> roles) {

  /** A caller who is not authenticated, and so may only see what is public. */
  public static final UserContext ANONYMOUS = new UserContext("", Set.of());

  public UserContext {
    if (username == null) {
      throw new IllegalArgumentException("Username cannot be null");
    }
    if (roles == null) {
      throw new IllegalArgumentException("Roles cannot be null");
    }
  }

  public static UserContext of(String username, Set<String> roles) {
    return new UserContext(username, roles);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    UserContext that = (UserContext) o;
    return Objects.equals(username, that.username) && Objects.equals(roles, that.roles);
  }

  @Override
  public int hashCode() {
    return Objects.hash(username, roles);
  }
}
