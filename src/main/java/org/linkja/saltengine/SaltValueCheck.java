package org.linkja.saltengine;

import org.linkja.core.LinkjaException;
import org.linkja.core.SaltFile;

/**
 * Refuses values that a salt file cannot hold, and IDs that the other Linkja programs cannot use in a file name.
 */
final class SaltValueCheck {
  // The salt file puts its values on one line with the delimiter between them, so a value must not hold any of these.
  // Each entry is the character and its name for the error message.
  private static final String[][] REFUSED_IN_SALT_FILE_VALUES = {
    {SaltFile.SALT_FILE_DELIMITER, "comma"},
    {"\r", "carriage return"},
    {"\n", "line feed"}
  };

  // Refused in an ID, together with each control character. Hashing and matching put the ID in file names.
  private static final String[] REFUSED_IN_IDS = {"/", "\\", "..", "|", "\""};

  private SaltValueCheck() {}

  /**
   * Refuse a value that the salt file cannot hold, because the value has the salt file delimiter or a line break.
   * The error message shows a carriage return as \r and a line feed as \n, so the value cannot change how the
   * message prints.
   * @param label What the value is, for the error message (e.g. "site name")
   * @param value The value to check
   * @throws LinkjaException
   */
  static void checkSeparators(String label, String value) throws LinkjaException {
    for (String[] refused : REFUSED_IN_SALT_FILE_VALUES) {
      if (value.contains(refused[0])) {
        throw new LinkjaException(String.format("The %s '%s' has a %s. The salt file puts its values on one line "
                + "with commas between them, so a comma, a carriage return or a line feed is not allowed.",
                label, value.replace("\r", "\\r").replace("\n", "\\n"), refused[1]));
      }
    }
  }

  /**
   * Refuse a site ID or project name that fails checkSeparators, or that is not safe in a file name.
   * The message for an unsafe ID does not show the value, because a damaged salt file can have a secret salt in the
   * place of the project name.
   * @param label What the value is, for the error message (e.g. "site ID")
   * @param value The value to check
   * @throws LinkjaException
   */
  static void checkId(String label, String value) throws LinkjaException {
    checkSeparators(label, value);
    boolean unsafe = value.chars().anyMatch(Character::isISOControl);
    for (String refused : REFUSED_IN_IDS) {
      unsafe |= value.contains(refused);
    }
    if (unsafe) {
      throw new LinkjaException(String.format("The %s has a character that is not allowed. "
              + "Remove each %s and control character from it.", label, String.join(", ", REFUSED_IN_IDS)));
    }
  }
}
