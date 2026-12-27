package org.linkja.saltengine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.linkja.core.LinkjaException;
import org.linkja.core.SaltFile;

import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class UnsafeIdTest {
  private static final String PROJECT_NAME = "Test Project";
  private static final String SITES_FILE_NAME = "sites.csv";
  private static final String EXISTING_SALT_FILE_NAME = "existing-salt.txt";
  private static final String INVENTED_PRIVATE_SALT = "0123456789abcdef0123456789abcdef";
  private static final String INVENTED_PROJECT_SALT = "fedcba9876543210fedcba9876543210";
  // The tests compare the full message, so they also prove that it does not give the refused value
  private static final String REFUSAL =
      "The %s has a character that is not allowed. Remove each /, \\, .., |, \" and control character from it.";

  @Retention(RetentionPolicy.RUNTIME)
  @ParameterizedTest
  @ValueSource(strings = {"../escape", "a/b", "a\\b", "a..b", "a|b", "a\"b", "a\tb", "a\0b", "a\u007fb", "a\u0085b"})
  private @interface UnsafeValues {}

  private static SaltEngine engineWithSite(Path folder, String siteID, String siteName) throws IOException {
    String rows = String.format("001,Test 1%n\"%s\",\"%s\"%n",
        siteID.replace("\"", "\"\""), siteName.replace("\"", "\"\""));
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(Files.writeString(folder.resolve(SITES_FILE_NAME), rows).toFile());
    return engine;
  }

  private static void useExistingSaltFile(SaltEngine engine, Path folder, String projectName) throws IOException {
    String line = String.join(",", "009", "Test 9", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, projectName);
    engine.setSaltFile(Files.writeString(folder.resolve(EXISTING_SALT_FILE_NAME), line + "\n").toFile());
  }

  private static Set<String> fileNames(Path folder) throws IOException {
    try (var files = Files.list(folder)) {
      return files.map(file -> file.getFileName().toString()).collect(Collectors.toSet());
    }
  }

  @UnsafeValues
  void generate_UnsafeSiteIDWritesNoSaltFile(String unsafe, @TempDir Path folder) throws Exception {
    SaltEngine engine = engineWithSite(folder, unsafe, "Test 2");
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertEquals(String.format(REFUSAL, "site ID"), exception.getMessage());
    assertEquals(Set.of(SITES_FILE_NAME), fileNames(folder));
  }

  @UnsafeValues
  void setProjectName_UnsafeValue(String unsafe) {
    SaltEngine engine = new SaltEngine();

    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.setProjectName(unsafe));
    assertEquals(String.format(REFUSAL, "project name"), exception.getMessage());
    assertNull(engine.getProjectName());
  }

  @UnsafeValues
  void addSites_UnsafeSiteIDWritesNoSaltFile(String unsafe, @TempDir Path folder) throws Exception {
    SaltEngine engine = engineWithSite(folder, unsafe, "Test 2");
    useExistingSaltFile(engine, folder, PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::addSites);
    assertEquals(String.format(REFUSAL, "site ID"), exception.getMessage());
    assertEquals(Set.of(SITES_FILE_NAME, EXISTING_SALT_FILE_NAME), fileNames(folder));
  }

  @UnsafeValues
  void addSites_UnsafeProjectNameInSaltFileWritesNoSaltFile(String unsafe, @TempDir Path folder) throws Exception {
    SaltEngine engine = engineWithSite(folder, "002", "Test 2");
    useExistingSaltFile(engine, folder, unsafe);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::addSites);
    assertEquals(String.format(REFUSAL, "project name"), exception.getMessage());
    assertEquals(Set.of(SITES_FILE_NAME, EXISTING_SALT_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_SiteNameKeepsPathCharacters(@TempDir Path folder) throws Exception {
    String siteName = "North / South \\ East | \"West\" ..";
    SaltEngine engine = engineWithSite(folder, "002", siteName);
    engine.setProjectName(PROJECT_NAME);
    engine.generate();

    SaltFile loaded = new SaltFile();
    loaded.load(folder.resolve(loaded.getSaltFileName(PROJECT_NAME, "002")).toFile());
    assertEquals(siteName, loaded.getSiteName());
  }
}
