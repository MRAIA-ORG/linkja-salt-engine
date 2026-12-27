package org.linkja.saltengine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.linkja.core.LinkjaException;
import org.linkja.core.SaltFile;
import org.linkja.core.Site;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A site list can start with a UTF-8 byte order mark (BOM), e.g. a "CSV UTF-8" file from Excel. The program must read
 * the same sites with and without it. All values are invented.
 */
class SitesFileBomTest {
  private static final String BOM = "\uFEFF";
  private static final String PROJECT_NAME = "Test Project";
  private static final String EXISTING_SALT_LINE = String.join(",", "009", "Test 9",
    "0123456789abcdef0123456789abcdef", "fedcba9876543210fedcba9876543210", PROJECT_NAME);

  @TempDir
  Path folder;

  private File sitesFile(String content) throws IOException {
    return Files.writeString(folder.resolve("sites.csv"), content).toFile();
  }

  /** Loads a site list with this text. Returns each site as "ID|name". */
  private List<String> load(String content) throws Exception {
    return new SaltEngine().loadSites(sitesFile(content)).stream()
      .map(site -> site.getSiteID() + "|" + site.getSiteName()).toList();
  }

  /** The text of the new salt file for site 001. */
  private String saltFileOfFirstSite() throws Exception {
    String name = new SaltFile().getSaltFileName(PROJECT_NAME, "001");
    return Files.readString(folder.resolve(name));
  }

  @ParameterizedTest
  @ValueSource(strings = {"001,Test 1\n002,Test 2\n", "\"001\",\"Test 1\"\n002,Test 2\n", "\n001,Test 1\n002,Test 2\n"})
  void loadSites_NoBomKeepsTheFirstCharacter(String content) throws Exception {
    assertEquals(List.of("001|Test 1", "002|Test 2"), load(content));
  }

  @ParameterizedTest
  @ValueSource(strings = {"001,Test 1\n002,Test 2\n", "\"001\",\"Test 1\"\n002,Test 2\n", "\n001,Test 1\n002,Test 2\n"})
  void loadSites_BomIsIgnored(String content) throws Exception {
    assertEquals(List.of("001|Test 1", "002|Test 2"), load(BOM + content));
  }

  @Test
  void loadSites_OnlyTheFirstBomIsRemoved() throws Exception {
    assertEquals(List.of(BOM + "001|Test 1", BOM + "002|Test 2"),
      load(BOM + BOM + "001,Test 1\n" + BOM + "002,Test 2\n"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", BOM})
  void loadSites_NoRowsGivesNoSites(String content) throws Exception {
    assertEquals(List.of(), load(content));
  }

  @ParameterizedTest
  @ValueSource(strings = {",Test 1\n", "  ,Test 1\n"})
  void loadSites_BomBeforeABlankSiteIDIsRefused(String content) {
    LinkjaException exception = assertThrows(LinkjaException.class, () -> load(BOM + content));
    assertEquals("Row 1 a blank site ID, which is not allowed.", exception.getMessage());
  }

  @Test
  void validateSites_BomDoesNotHideADuplicateSiteID() throws Exception {
    SaltEngine engine = new SaltEngine();
    List<Site> sites = engine.loadSites(sitesFile(BOM + "001,Test 1\n001,Test 2\n"));
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(sites));
    assertEquals("Site IDs must be unique, but '001' was found more than once.", exception.getMessage());
  }

  @Test
  void generate_BomIsNotInTheSaltFile() throws Exception {
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile(BOM + "001,Test 1\n002,Test 2\n"));
    engine.setProjectName(PROJECT_NAME);
    engine.generate();
    assertTrue(saltFileOfFirstSite().startsWith("001,Test 1,"));
  }

  @Test
  void addSites_BomIsNotInTheSaltFile() throws Exception {
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile(BOM + "001,Test 1\n"));
    engine.setSaltFile(Files.writeString(folder.resolve("existing-salt.txt"), EXISTING_SALT_LINE + "\n").toFile());
    engine.addSites();
    assertTrue(saltFileOfFirstSite().startsWith("001,Test 1,"));
  }
}
