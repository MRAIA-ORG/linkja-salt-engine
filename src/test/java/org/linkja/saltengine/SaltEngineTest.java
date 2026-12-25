package org.linkja.saltengine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.linkja.core.FileHelper;
import org.linkja.core.LinkjaException;
import org.linkja.core.SaltFile;
import org.linkja.core.Site;
import org.mockito.Mockito;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SaltEngineTest {
  @Test
  void loadSites_FileNotFound() {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> false);

    SaltEngine engine = new SaltEngine(fileHelperMock);
    File file = new File("/test/path/assumed/invalid");
    assertThrows(FileNotFoundException.class, () -> engine.loadSites(file));
  }

  @Test
  void loadSites_EmptyFile() throws URISyntaxException, FileNotFoundException, LinkjaException {
    ClassLoader classLoader = getClass().getClassLoader();
    File sitesFile = new File(classLoader.getResource("empty-sites-file.csv").toURI());

    SaltEngine engine = new SaltEngine();
    List<Site> sites = engine.loadSites(sitesFile);
    assertEquals(0, sites.size());
  }

  @Test
  void loadSites_InvalidFile() throws URISyntaxException {
    ClassLoader classLoader = getClass().getClassLoader();
    File sitesFile = new File(classLoader.getResource("invalid-sites-file.csv").toURI());

    SaltEngine engine = new SaltEngine();
    assertThrows(LinkjaException.class, () -> engine.loadSites(sitesFile));
  }

  @Test
  void loadSites_ValidFile() throws URISyntaxException, LinkjaException, FileNotFoundException {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> true);
    ClassLoader classLoader = getClass().getClassLoader();
    File sitesFile = new File(classLoader.getResource("valid-sites-file.csv").toURI());

    SaltEngine engine = new SaltEngine(fileHelperMock);
    List<Site> sites = engine.loadSites(sitesFile);
    assertEquals(3, sites.size());
  }

  @Test
  void validateSites_Null() throws NoSuchFieldException {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> true);
    SaltEngine engine = new SaltEngine(fileHelperMock);
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(null));
    assertEquals("You must specify at least one site", exception.getMessage());
  }

  @Test
  void validateSites_Empty() throws NoSuchFieldException {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> true);
    ArrayList<Site> sites = new ArrayList<Site>();
    SaltEngine engine = new SaltEngine(fileHelperMock);
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(sites));
    assertEquals("You must specify at least one site", exception.getMessage());
  }

  @Test
  void validateSites_DuplicateID() throws NoSuchFieldException, FileNotFoundException {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> true);
    ArrayList<Site> sites = new ArrayList<Site>() {{
      add(new Site("1", "Test 1"));
      add(new Site("1", "Test 2"));
    }};
    SaltEngine engine = new SaltEngine(fileHelperMock);
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(sites));
    assertEquals("Site IDs must be unique, but '1' was found more than once.", exception.getMessage());
  }

  @Test
  void validateSites_DuplicateName() throws NoSuchFieldException, FileNotFoundException {
    FileHelper fileHelperMock = Mockito.mock(FileHelper.class);
    Mockito.when(fileHelperMock.exists(Mockito.any(File.class))).thenAnswer(invoke -> true);
    ArrayList<Site> sites = new ArrayList<Site>() {{
      add(new Site("1", "Test"));
      add(new Site("2", "Test"));
    }};
    SaltEngine engine = new SaltEngine(fileHelperMock);
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(sites));
    assertEquals("Site names must be unique, but 'Test' was found more than once.", exception.getMessage());
  }

  @Test
  void setProjectName_NullEmpty() {
    SaltEngine engine = new SaltEngine();
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.setProjectName(null));
    assertTrue(exception.getMessage().equals("You must set a project name that is at least 1 non-whitespace character long"));

    exception = assertThrows(LinkjaException.class, () -> engine.setProjectName(""));
    assertTrue(exception.getMessage().equals("You must set a project name that is at least 1 non-whitespace character long"));

    exception = assertThrows(LinkjaException.class, () -> engine.setProjectName("  "));
    assertTrue(exception.getMessage().equals("You must set a project name that is at least 1 non-whitespace character long"));
  }

  @Test
  void setProjectName_Valid() throws LinkjaException {
    SaltEngine engine = new SaltEngine();
    engine.setProjectName("a");
    assertEquals("a", engine.getProjectName());
    engine.setProjectName("a  ");
    assertEquals("a", engine.getProjectName());
    engine.setProjectName("  a");
    assertEquals("a", engine.getProjectName());
    engine.setProjectName("abcdefghijklmnopqrstuvwxyz 0123456789");
    assertEquals("abcdefghijklmnopqrstuvwxyz 0123456789", engine.getProjectName());
  }

  // Invented values for the salt file tests
  private static final String PROJECT_NAME = "Test Project";
  private static final String NAME_WITH_COMMA = "North Clinic, Medical Center East";
  private static final String NAME_WITH_LINE_FEED = "North Clinic\nMedical Center East";
  private static final String NAME_WITH_CARRIAGE_RETURN = "North Clinic\rMedical Center East";
  private static final String SITES_FILE_NAME = "sites.csv";
  private static final String EXISTING_SALT_FILE_NAME = "existing-salt.txt";
  private static final String INVENTED_PRIVATE_SALT = "0123456789abcdef0123456789abcdef";
  private static final String INVENTED_PROJECT_SALT = "fedcba9876543210fedcba9876543210";

  private static File writeFile(Path folder, String name, String content) throws IOException {
    return Files.writeString(folder.resolve(name), content).toFile();
  }

  private static List<String> fileNames(Path folder) throws IOException {
    try (var files = Files.list(folder)) {
      return files.map(file -> file.getFileName().toString()).sorted().toList();
    }
  }

  private static void assertSiteRefused(String siteID, String siteName, String expectedMessage) throws FileNotFoundException {
    List<Site> sites = List.of(new Site(siteID, siteName));
    SaltEngine engine = new SaltEngine();
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.validateSites(sites));
    assertEquals(expectedMessage, exception.getMessage());
  }

  @Test
  void validateSites_CommaInSiteID() throws FileNotFoundException {
    assertSiteRefused("0,1", "Test 1",
      "The site ID '0,1' has a comma. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
  }

  @Test
  void validateSites_CommaInSiteName() throws FileNotFoundException {
    assertSiteRefused("001", NAME_WITH_COMMA,
      "The site name '" + NAME_WITH_COMMA + "' has a comma. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
  }

  @Test
  void validateSites_LineBreakInSiteName() throws FileNotFoundException {
    assertSiteRefused("001", NAME_WITH_LINE_FEED,
      "The site name 'North Clinic\\nMedical Center East' has a line feed. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
    assertSiteRefused("001", NAME_WITH_CARRIAGE_RETURN,
      "The site name 'North Clinic\\rMedical Center East' has a carriage return. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
  }

  @Test
  void validateSites_LineBreakInSiteID() throws FileNotFoundException {
    assertSiteRefused("0\n1", "Test 1",
      "The site ID '0\\n1' has a line feed. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
  }

  @Test
  void validateSites_CommaBeforeLineBreaksShowsEachLineBreak() throws FileNotFoundException {
    assertSiteRefused("001", "North Clinic,\r\nMedical Center East",
      "The site name 'North Clinic,\\r\\nMedical Center East' has a comma. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.");
  }

  @Test
  void setProjectName_CommaOrLineBreak() {
    SaltEngine engine = new SaltEngine();
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.setProjectName("Test, Project"));
    assertEquals("The project name 'Test, Project' has a comma. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.",
      exception.getMessage());

    exception = assertThrows(LinkjaException.class, () -> engine.setProjectName("Test\nProject"));
    assertEquals("The project name 'Test\\nProject' has a line feed. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.",
      exception.getMessage());

    exception = assertThrows(LinkjaException.class, () -> engine.setProjectName("Test\rProject"));
    assertEquals("The project name 'Test\\rProject' has a carriage return. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.",
      exception.getMessage());
    assertNull(engine.getProjectName());
  }

  @Test
  void generate_CommaInSiteNameWritesNoSaltFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,\"" + NAME_WITH_COMMA + "\"\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(LinkjaException.class, engine::generate);
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_KeepsSaltFileLayout(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);
    engine.generate();

    List<String> names = fileNames(folder);
    assertEquals(3, names.size());
    HashSet<String> siteValues = new HashSet<String>();
    HashSet<String> privateSalts = new HashSet<String>();
    HashSet<String> projectSalts = new HashSet<String>();
    for (String name : names) {
      if (name.equals(SITES_FILE_NAME)) {
        continue;
      }
      List<String> lines = Files.readAllLines(folder.resolve(name));
      assertEquals(1, lines.size());
      String[] values = lines.get(0).split(",", -1);
      assertEquals(5, values.length);
      siteValues.add(values[0] + "," + values[1]);
      assertEquals(SaltEngine.DEFAULT_TOKEN_LENGTH * 2, values[2].length());
      privateSalts.add(values[2]);
      assertEquals(SaltEngine.DEFAULT_TOKEN_LENGTH * 2, values[3].length());
      projectSalts.add(values[3]);
      assertEquals(PROJECT_NAME, values[4]);
    }
    assertEquals(new HashSet<String>(List.of("001,Test 1", "002,Test 2")), siteValues);
    assertEquals(2, privateSalts.size());
    assertEquals(1, projectSalts.size());
  }

  @Test
  void addSites_CommaInSiteNameWritesNoSaltFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "003,\"" + NAME_WITH_COMMA + "\"\n");
    File saltFile = writeFile(folder, EXISTING_SALT_FILE_NAME,
      String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(saltFile);

    assertThrows(LinkjaException.class, engine::addSites);
    assertEquals(List.of(EXISTING_SALT_FILE_NAME, SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void addSites_SaltFileWithSixValues(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "003,Test 3\n");
    // The name of the first site has a comma, so this file has six values
    File saltFile = writeFile(folder, EXISTING_SALT_FILE_NAME,
      String.join(",", "001", NAME_WITH_COMMA, INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n");
    assertEquals(6, Files.readAllLines(saltFile.toPath()).get(0).split(",", -1).length);
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(saltFile);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::addSites);
    assertEquals(String.format("The salt file %s must have exactly one line with 5 values. Make this salt file again.", saltFile),
      exception.getMessage());
    assertEquals(List.of(EXISTING_SALT_FILE_NAME, SITES_FILE_NAME), fileNames(folder));
  }

  private static void assertExistingSaltFileRefused(Path folder, String saltFileContent) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "003,Test 3\n");
    File saltFile = writeFile(folder, EXISTING_SALT_FILE_NAME, saltFileContent);
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(saltFile);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::addSites);
    assertEquals(String.format("The salt file %s must have exactly one line with 5 values. Make this salt file again.", saltFile),
      exception.getMessage());
    assertEquals(List.of(EXISTING_SALT_FILE_NAME, SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void addSites_SaltFileWithCommaAtEndOfLine(@TempDir Path folder) throws Exception {
    assertExistingSaltFileRefused(folder,
      String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + ",\n");
  }

  @Test
  void addSites_SaltFileWithTwoLines(@TempDir Path folder) throws Exception {
    assertExistingSaltFileRefused(folder,
      String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n"
        + String.join(",", "002", "Test 2", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n");
  }

  @Test
  void addSites_SaltFileWithFiveValues(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "003,Test 3\n");
    File saltFile = writeFile(folder, EXISTING_SALT_FILE_NAME,
      String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(saltFile);
    engine.addSites();

    List<String> names = new ArrayList<String>(fileNames(folder));
    assertEquals(3, names.size());
    names.remove(EXISTING_SALT_FILE_NAME);
    names.remove(SITES_FILE_NAME);
    String[] values = Files.readAllLines(folder.resolve(names.get(0))).get(0).split(",", -1);
    assertEquals(5, values.length);
    assertEquals("003", values[0]);
    assertEquals("Test 3", values[1]);
    assertEquals(SaltEngine.DEFAULT_TOKEN_LENGTH * 2, values[2].length());
    assertEquals(INVENTED_PROJECT_SALT, values[3]);
    assertEquals(PROJECT_NAME, values[4]);
  }

  @Test
  void generate_FailureAtSecondSiteLeavesNoSaltFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    SaltEngine engine = new SaltEngine() {
      private int tokenCalls = 0;

      @Override
      public String generateToken(int tokenLength) throws LinkjaException {
        tokenCalls++;
        if (tokenCalls == 3) {
          throw new LinkjaException("Simulated token failure");
        }
        return super.generateToken(tokenLength);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(LinkjaException.class, engine::generate);
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_FolderWithSecondFileNameLeavesNoSaltFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    String secondFileName = new SaltFile().getSaltFileName(PROJECT_NAME, "002");
    Files.createDirectory(folder.resolve(secondFileName));
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(Exception.class, engine::generate);
    assertEquals(List.of(SITES_FILE_NAME, secondFileName).stream().sorted().toList(), fileNames(folder));
  }

  @Test
  void generate_ExistingTargetFileStopsAndKeepsContent(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    String firstFileName = new SaltFile().getSaltFileName(PROJECT_NAME, "001");
    String originalContent = "existing content\n";
    File existingFile = writeFile(folder, firstFileName, originalContent);
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(LinkjaException.class, engine::generate);
    assertEquals(originalContent, Files.readString(existingFile.toPath()));
    assertEquals(List.of(SITES_FILE_NAME, firstFileName).stream().sorted().toList(), fileNames(folder));
  }

  @Test
  void generate_CollidingSiteIdsStopAndWriteNoFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "0-1,Test 1\n01,Test 2\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(LinkjaException.class, engine::generate);
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void addSites_FailureAtSecondSiteLeavesNoNewSaltFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "002,Test 2\n003,Test 3\n");
    String existingContent = String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n";
    File saltFile = writeFile(folder, EXISTING_SALT_FILE_NAME, existingContent);
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          throw new IOException("Simulated write failure");
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(saltFile);

    assertThrows(IOException.class, engine::addSites);
    assertEquals(existingContent, Files.readString(saltFile.toPath()));
    assertEquals(List.of(EXISTING_SALT_FILE_NAME, SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_SaveFailsBeforeCreatingSecondFileDeletesFirstFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    String unrelatedContent = "keep me\n";
    writeFile(folder, "notes.txt", unrelatedContent);
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          throw new IOException("Simulated write failure before creating file");
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(IOException.class, engine::generate);
    assertEquals(List.of("notes.txt", SITES_FILE_NAME), fileNames(folder));
    assertEquals(unrelatedContent, Files.readString(folder.resolve("notes.txt")));
  }

  @Test
  void generate_SaveFailsAfterCreatingSecondFileDeletesBothFiles(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          Files.writeString(destination.toPath(), "partial");
          throw new IOException("Simulated write failure after creating file");
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertThrows(IOException.class, engine::generate);
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_ReadBackMismatchFailsAndDeletesAllCreatedFiles(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          SaltFile altered = new SaltFile();
          altered.setSite(new Site(file.getSiteID(), "Wrong Site Name"));
          altered.setPrivateSalt(file.getPrivateSalt());
          altered.setProjectSalt(file.getProjectSalt());
          altered.setProjectName(file.getProjectName());
          altered.save(destination);
          return;
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertTrue(exception.getMessage().contains("did not match written values"));
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void generate_SecondFileMadeByAnotherProgramKeepsItsContent(boolean writable, @TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    Path otherFile = folder.resolve(new SaltFile().getSaltFileName(PROJECT_NAME, "002"));
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 1) {
          Files.writeString(otherFile, "other program\n");
          assertTrue(otherFile.toFile().setWritable(writable));
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    Exception exception = assertThrows(Exception.class, engine::generate);
    assertEquals("other program\n", Files.readString(otherFile));
    assertTrue(exception.getMessage().startsWith("Could not create salt file " + otherFile.getFileName()));
    assertInstanceOf(FileAlreadyExistsException.class, exception.getCause());
    assertEquals(List.of(SITES_FILE_NAME, otherFile.getFileName().toString()).stream().sorted().toList(), fileNames(folder));
  }

  @Test
  void generate_FailedDeleteKeepsFirstErrorAndNamesTheFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    String firstFileName = new SaltFile().getSaltFileName(PROJECT_NAME, "001");
    IOException firstError = new IOException("No space left on device");
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          // A folder that is not empty cannot be deleted
          Path firstFile = folder.resolve(firstFileName);
          Files.delete(firstFile);
          Files.createDirectory(firstFile);
          Files.createFile(firstFile.resolve("blocker"));
          throw firstError;
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertTrue(exception.getMessage().contains("No space left on device"));
    assertTrue(exception.getMessage().contains("Could not delete created files: " + firstFileName));
    assertSame(firstError, exception.getCause());
    assertEquals(List.of(SITES_FILE_NAME, firstFileName).stream().sorted().toList(), fileNames(folder));
  }

  @Test
  void generate_ErrorInSaveLeavesNoSaltFileAndThrowsTheSameError(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    Error error = new Error("Simulated error");
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          Files.writeString(destination.toPath(), "partial");
          throw error;
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    assertSame(error, assertThrows(Error.class, engine::generate));
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_ErrorAndFailedDeleteNamesTheFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n002,Test 2\n");
    String firstFileName = new SaltFile().getSaltFileName(PROJECT_NAME, "001");
    Error error = new Error("Simulated error");
    SaltEngine engine = new SaltEngine() {
      private int saveCalls = 0;

      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        saveCalls++;
        if (saveCalls == 2) {
          // A folder that is not empty cannot be deleted
          Path firstFile = folder.resolve(firstFileName);
          Files.delete(firstFile);
          Files.createDirectory(firstFile);
          Files.createFile(firstFile.resolve("blocker"));
          throw error;
        }
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertTrue(exception.getMessage().contains("Could not delete created files: " + firstFileName));
    assertSame(error, exception.getCause());
    assertEquals(List.of(SITES_FILE_NAME, firstFileName).stream().sorted().toList(), fileNames(folder));
  }

  @Test
  void generate_UnreadableSavedFileKeepsTheReasonWithoutSaltValues(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n");
    List<String> salts = new ArrayList<>();
    SaltEngine engine = new SaltEngine() {
      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        salts.add(file.getPrivateSalt());
        salts.add(file.getProjectSalt());
        // A project salt that is too short makes SaltFile.load throw
        Files.writeString(destination.toPath(),
          String.join(",", "001", "Test 1", file.getPrivateSalt(), "short", PROJECT_NAME) + "\n");
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertNotNull(exception.getCause());
    assertTrue(exception.getMessage().contains(exception.getCause().getMessage()));
    for (String salt : salts) {
      assertFalse(exception.getMessage().contains(salt));
      assertFalse(exception.getCause().getMessage().contains(salt));
    }
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2, 3, 4})
  void generate_ReadBackDifferenceInAnyValueFails(int position, @TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "001,Test 1\n");
    List<String> salts = new ArrayList<>();
    SaltEngine engine = new SaltEngine() {
      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        salts.add(file.getPrivateSalt());
        salts.add(file.getProjectSalt());
        String[] values = {file.getSiteID(), file.getSiteName(), file.getPrivateSalt(), file.getProjectSalt(), file.getProjectName()};
        values[position] = "differentValue";
        Files.writeString(destination.toPath(), String.join(",", values) + "\n");
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertTrue(exception.getMessage().contains("did not match written values"));
    for (String salt : salts) {
      assertFalse(exception.getMessage().contains(salt));
    }
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generate_SiteIdsThatDifferOnlyInCaseWriteNoFile(@TempDir Path folder) throws Exception {
    File sitesFile = writeFile(folder, SITES_FILE_NAME, "ab,Test 1\nAB,Test 2\n");
    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);

    LinkjaException exception = assertThrows(LinkjaException.class, engine::generate);
    assertTrue(exception.getMessage().startsWith("Two or more sites produce the same salt file name"));
    assertEquals(List.of(SITES_FILE_NAME), fileNames(folder));
  }

  @Test
  void generateToken_SizeViolation() {
    SaltEngine engine = new SaltEngine();
    LinkjaException exception = assertThrows(LinkjaException.class, () -> engine.generateToken(-1));
    assertTrue(exception.getMessage().equals("The token must be between 32 and 1024 characters, but -1 were requested."));

    exception = assertThrows(LinkjaException.class, () -> engine.generateToken(SaltEngine.MINIMUM_TOKEN_LENGTH - 1));
    assertTrue(exception.getMessage().equals("The token must be between 32 and 1024 characters, but 31 were requested."));

    exception = assertThrows(LinkjaException.class, () -> engine.generateToken(SaltEngine.MAXIMUM_TOKEN_LENGTH + 1));
    assertTrue(exception.getMessage().equals("The token must be between 32 and 1024 characters, but 1025 were requested."));
  }

  @Test
  void generateToken_DefaultLength() throws LinkjaException {
    SaltEngine engine = new SaltEngine();
    String token = engine.generateToken();
    assertEquals(SaltEngine.DEFAULT_TOKEN_LENGTH * 2, token.length());
  }

  @Test
  void generateToken_NonDefaultLength() throws LinkjaException {
    SaltEngine engine = new SaltEngine();
    // Note that the expected length is 2x the input length
    assertEquals(74,  engine.generateToken(37).length());
    assertEquals(202,  engine.generateToken(101).length());
  }

  @Test
  void generateToken_ChangesMultipleIterations() throws LinkjaException {
    SaltEngine engine = new SaltEngine();

    // While this isn't an exhaustive validation of whether or not we get duplicate tokens, it provides simple assurance
    // that we don't have a bug that explicitly causes repeats to appear.
    HashSet<String> tokens = new HashSet<String>();
    for (int index = 0; index < 100; index++) {
      String token = engine.generateToken();
      assertFalse(tokens.contains(token));
      tokens.add(token);
    }
  }

  @Test
  void generateToken_ChangesMultipleInstances() throws LinkjaException {
    // While this isn't an exhaustive validation of whether or not we get duplicate tokens, it provides simple assurance
    // that we don't have a bug that explicitly causes repeats to appear each time a salt engine is created and we
    // get the first token.
    HashSet<String> tokens = new HashSet<String>();
    for (int index = 0; index < 100; index++) {
      SaltEngine engine = new SaltEngine();
      String token = engine.generateToken();
      assertFalse(tokens.contains(token));
      tokens.add(token);
    }
  }
}
