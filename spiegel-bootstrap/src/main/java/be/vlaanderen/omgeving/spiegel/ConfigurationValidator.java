package be.vlaanderen.omgeving.spiegel;

import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

/**
 * Reports what {@link ConfigurationMapper} finds wrong, together with the violations of the
 * constraints on {@link SpiegelProperties}, so that start-up names all of them at once.
 */
final class ConfigurationValidator implements Validator {

  @Override
  public boolean supports(Class<?> type) {
    return SpiegelProperties.class.equals(type);
  }

  @Override
  public void validate(Object target, Errors errors) {
    for (String violation : ConfigurationMapper.map((SpiegelProperties) target).violations()) {
      errors.reject("configuration", violation);
    }
  }
}
