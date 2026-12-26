package org.linkja.saltengine;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.linkja.core.*;
import org.linkja.crypto.Library;

import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.*;

public class SaltEngine {
  public static final char SITE_FILE_DELIMITER = ',';
  public static final int SITE_FILE_COLUMN_COUNT = 2;

  public static final int MINIMUM_TOKEN_LENGTH = 32;
  public static final int DEFAULT_TOKEN_LENGTH = MINIMUM_TOKEN_LENGTH;
  public static final int MAXIMUM_TOKEN_LENGTH = 1024;

  // Location of fields in the sites CSV file
  public static final int SITE_ID_INDEX = 0;
  public static final int SITE_NAME_INDEX = 1;

  // The salt file puts its values on one line with the delimiter between them, so a value must not hold any of these.
  // Each entry is the character and its name for the error message.
  private static final String[][] REFUSED_IN_SALT_FILE_VALUES = {
    {SaltFile.SALT_FILE_DELIMITER, "comma"},
    {"\r", "carriage return"},
    {"\n", "line feed"}
  };

  // Used across all modes
  private File sitesFile;

  // Used for generating a new project
  private String projectName;

  // Used for adding sites to an existing project
  private File saltFile;

  private FileHelper fileHelper;

  public SaltEngine() {
    fileHelper = new FileHelper();
  }

  /**
   * Used for unit testing - use empty constructor otherwise
   * @param helper
   */
  public SaltEngine(FileHelper helper) {
    fileHelper = helper;
  }

  public String getProjectName() {
    return projectName;
  }

  public void setProjectName(String projectName) throws LinkjaException {
    if (projectName == null || projectName.trim().equals("")) {
      throw new LinkjaException("You must set a project name that is at least 1 non-whitespace character long");
    }

    String trimmedName = projectName.trim();
    refuseSaltFileSeparators("project name", trimmedName);
    this.projectName = trimmedName;
  }

  /**
   * Refuse a value that the salt file cannot hold, because the value has the salt file delimiter or a line break.
   * The error message shows a carriage return as \r and a line feed as \n, so the value cannot change how the
   * message prints.
   * @param label What the value is, for the error message (e.g. "site name")
   * @param value The value to check
   * @throws LinkjaException
   */
  private static void refuseSaltFileSeparators(String label, String value) throws LinkjaException {
    for (String[] refused : REFUSED_IN_SALT_FILE_VALUES) {
      if (value.contains(refused[0])) {
        throw new LinkjaException(String.format("The %s '%s' has a %s. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.",
                label, value.replace("\r", "\\r").replace("\n", "\\n"), refused[1]));
      }
    }
  }

  public File getSitesFile() {
    return sitesFile;
  }

  public void setSitesFile(File sitesFile) throws FileNotFoundException {
    if (!fileHelper.exists(sitesFile)) {
      throw new FileNotFoundException(String.format("Unable to find site configuration file %s", sitesFile.toString()));
    }
    this.sitesFile = sitesFile;
  }

  public void setSitesFile(String sitesFile) throws FileNotFoundException {
    File file = new File(sitesFile);
    setSitesFile(file);
  }

  public File getSaltFile() {
    return saltFile;
  }

  public void setSaltFile(File saltFile) throws FileNotFoundException {
    if (!fileHelper.exists(saltFile)) {
      throw new FileNotFoundException(String.format("Unable to find your salt file %s", saltFile.toString()));
    }
    this.saltFile = saltFile;
  }

  public void setSaltFile(String setSaltFile) throws FileNotFoundException {
    File file = new File(setSaltFile);
    setSaltFile(file);
  }

  private record PlannedSaltFile(SaltFile saltFile, File targetFile) {}

  /**
   * Generate the salts for the configured sites
   */
  public void generate() throws Exception {
    Path parentPath = getSiteFileParentPath();
    List<Site> sites = loadSites(this.sitesFile);
    validateSites(sites);
    List<File> targetFiles = resolveAndCheckTargetFiles(sites, this.projectName, parentPath);
    String projectToken = generateToken();
    generateAllSaltFiles(sites, targetFiles, projectToken, this.projectName);
  }

  public void addSites() throws Exception {
    Path parentPath = getSiteFileParentPath();
    List<Site> sites = loadSites(this.sitesFile);
    validateSites(sites);
    validateExistingSaltFile(this.saltFile);

    SaltFile existingFile = new SaltFile();
    existingFile.load(this.saltFile);
    String projectToken = existingFile.getProjectSalt();
    String projectName = existingFile.getProjectName();

    List<File> targetFiles = resolveAndCheckTargetFiles(sites, projectName, parentPath);
    generateAllSaltFiles(sites, targetFiles, projectToken, projectName);
  }

  /**
   * Refuse an existing salt file that does not have exactly one line with the expected number of values.
   * The error message never shows a value of the file.
   * @param existingSaltFile
   * @throws LinkjaException
   * @throws IOException
   */
  private void validateExistingSaltFile(File existingSaltFile) throws LinkjaException, IOException {
    List<String> lines = Files.readAllLines(existingSaltFile.toPath());
    // A limit of -1 keeps empty values at the end of the line in the count
    if (lines.size() != 1 || lines.get(0).split(SaltFile.SALT_FILE_DELIMITER, -1).length != SaltFile.NUM_SALT_PARTS) {
      throw new LinkjaException(String.format("The salt file %s must have exactly one line with %d values. Make this salt file again.",
              existingSaltFile, SaltFile.NUM_SALT_PARTS));
    }
  }

  /**
   * Build all target salt file paths and refuse before writing if any name collides (case-insensitive) or already exists.
   */
  private List<File> resolveAndCheckTargetFiles(List<Site> sites, String projectName, Path parentPath) throws LinkjaException {
    List<File> targetFiles = new ArrayList<>(sites.size());
    Set<String> seenNames = new HashSet<>();
    List<String> duplicateNames = new ArrayList<>();
    List<String> existingNames = new ArrayList<>();
    SaltFile nameHelper = new SaltFile();

    for (Site site : sites) {
      String fileName = nameHelper.getSaltFileName(projectName, site.getSiteID());
      if (!seenNames.add(fileName.toLowerCase(Locale.ROOT))) {
        duplicateNames.add(fileName);
      }
      File targetFile = parentPath.resolve(fileName).toFile();
      if (Files.exists(targetFile.toPath(), LinkOption.NOFOLLOW_LINKS)) {
        existingNames.add(fileName);
      }
      targetFiles.add(targetFile);
    }

    if (!duplicateNames.isEmpty()) {
      throw new LinkjaException("Two or more sites produce the same salt file name: " + String.join(", ", duplicateNames));
    }
    if (!existingNames.isEmpty()) {
      throw new LinkjaException("Target salt file already exists, so no files were written: " + String.join(", ", existingNames));
    }
    return targetFiles;
  }

  private void generateAllSaltFiles(List<Site> sites, List<File> targetFiles, String projectToken, String projectName) throws Exception {
    List<PlannedSaltFile> plannedFiles = new ArrayList<>(sites.size());
    for (int i = 0; i < sites.size(); i++) {
      SaltFile file = new SaltFile();
      file.setSite(sites.get(i));
      file.setPrivateSalt(generateToken());
      file.setProjectSalt(projectToken);
      file.setProjectName(projectName);
      plannedFiles.add(new PlannedSaltFile(file, targetFiles.get(i)));
    }

    List<File> createdFiles = new ArrayList<>();
    for (PlannedSaltFile planned : plannedFiles) {
      File target = planned.targetFile();
      try {
        createTargetFile(target);
        createdFiles.add(target);
        saveSaltFile(planned.saltFile(), target);
        verifySavedSaltFile(planned.saltFile(), target);
      } catch (Throwable e) {
        // Throwable, so that an Error (e.g. no memory) also leaves no salt file of this run
        List<String> remaining = deleteCreatedFiles(createdFiles);
        if (!remaining.isEmpty()) {
          throw withCause(String.format("Failed to write salt files: %s. Could not delete created files: %s",
                  e.getMessage(), String.join(", ", remaining)), e);
        }
        throw e;
      }
    }
  }

  /**
   * Make an empty owner-only target file on POSIX file systems. This fails when something already has the name,
   * so a run only writes and deletes files that it made.
   */
  private static void createTargetFile(File target) throws LinkjaException {
    try {
      OwnerOnlyFile.createNew(target.toPath());
    } catch (IOException e) {
      throw withCause(String.format("Could not create salt file %s: %s", target.getName(), e), e);
    }
  }

  private static LinkjaException withCause(String message, Throwable cause) {
    LinkjaException exception = new LinkjaException(message);
    exception.initCause(cause);
    return exception;
  }

  /**
   * Write one salt file to disk. Kept as a separate method so tests can simulate a failed save.
   */
  protected void saveSaltFile(SaltFile file, File destination) throws Exception {
    file.save(destination);
  }

  private static void verifySavedSaltFile(SaltFile expected, File target) throws LinkjaException {
    SaltFile loaded = new SaltFile();
    try {
      loaded.load(target);
    } catch (Exception e) {
      // The messages of SaltFile.load give fixed text, lengths and paths, so they hold no salt value
      throw withCause(String.format("Failed to verify saved salt file %s: %s", target.getName(), e.getMessage()), e);
    }
    if (!Objects.equals(expected.getSiteID(), loaded.getSiteID())
        || !Objects.equals(expected.getSiteName(), loaded.getSiteName())
        || !Objects.equals(expected.getPrivateSalt(), loaded.getPrivateSalt())
        || !Objects.equals(expected.getProjectSalt(), loaded.getProjectSalt())
        || !Objects.equals(expected.getProjectName(), loaded.getProjectName())) {
      throw new LinkjaException("Saved salt file did not match written values: " + target.getName());
    }
  }

  private static List<String> deleteCreatedFiles(List<File> createdFiles) {
    List<String> remaining = new ArrayList<>();
    for (File created : createdFiles) {
      try {
        Files.deleteIfExists(created.toPath());
      } catch (IOException e) {
        remaining.add(created.getName());
      }
    }
    return remaining;
  }

  /**
   * Utility method to return the parent path where the specified site file is located
   * @return
   * @throws LinkjaException
   */
  private Path getSiteFileParentPath() throws LinkjaException {
    // Get the directory where the configuration file was specified.  That is going to be our directory for the
    // generated results.
    File parent = this.sitesFile.getAbsoluteFile().getParentFile();
    if (!parent.isDirectory()) {
      throw new LinkjaException("Unexpected error with the directory containing the sites configuration file");
    }

    return parent.toPath();
  }

  /**
   * Creates a random token string of the default length
   * @return
   * @throws LinkjaException
   */
  public String generateToken() throws LinkjaException {
    return generateToken(DEFAULT_TOKEN_LENGTH);
  }

  /**
   * Creates a random token string of the specified length
   * @param tokenLength
   * @return
   * @throws LinkjaException
   */
  public String generateToken(int tokenLength) throws LinkjaException {
    if (tokenLength < MINIMUM_TOKEN_LENGTH || tokenLength > MAXIMUM_TOKEN_LENGTH) {
      throw new LinkjaException(String.format("The token must be between %d and %d characters, but %d were requested.",
              MINIMUM_TOKEN_LENGTH, MAXIMUM_TOKEN_LENGTH, tokenLength));
    }

    return Library.generateToken(tokenLength);
  }

  /**
   * Load the site information from the provided file (assumed to be a CSV)
   * @param siteFile
   * @return
   * @throws LinkjaException
   * @throws FileNotFoundException
   */
  public List<Site> loadSites(File siteFile) throws LinkjaException, FileNotFoundException {
    List<Site> sites = new ArrayList<Site>();
    if (!fileHelper.exists(siteFile)) {
      throw new FileNotFoundException(String.format("Unable to find the site control file %s", siteFile.toString()));
    }

    try (BufferedReader csvReader = new BufferedReader(new FileReader(siteFile))) {
	  CSVFormat parsedFormat = CSVFormat.Builder.create().setDelimiter(SITE_FILE_DELIMITER).get();
      CSVParser parser = CSVParser.parse(csvReader, parsedFormat);
      for (CSVRecord csvRecord : parser) {
        if (csvRecord.size() != SITE_FILE_COLUMN_COUNT) {
          throw new LinkjaException(String.format("Row %d has %d columns.  The site control file must have exactly %d columns on each row: Site ID, Site Name",
                  csvRecord.getRecordNumber(), csvRecord.size(), SITE_FILE_COLUMN_COUNT));
        }

        Site site = new Site(csvRecord.get(SITE_ID_INDEX), csvRecord.get(SITE_NAME_INDEX));
        if (site.getSiteID().equals("")) {
          throw new LinkjaException(String.format("Row %d a blank site ID, which is not allowed.",
            csvRecord.getRecordNumber()));
        }
        if (site.getSiteName().equals("")) {
          throw new LinkjaException(String.format("Row %d a blank site name, which is not allowed.",
            csvRecord.getRecordNumber()));
        }
        sites.add(site);
      }
    } catch (IOException e) {
      throw new LinkjaException("There was an error loading the sites configuration file.  Please make sure the file exists, and that it is a valid CSV file.");
    }

    return sites;
  }

  /**
   * Perform validation of the list of sites that have been loaded.
   * @throws LinkjaException
   */
  public void validateSites(List<Site> sites) throws LinkjaException {
    // We consider an absence of sites to be invalid when this check is performed.  In normal initialization it's okay
    // if the sites is null/empty, but when we are explicitly validating we expect there to be something.
    if (sites == null || sites.size() == 0) {
      throw new LinkjaException("You must specify at least one site");
    }

    // Ensure that all of the site IDs and key files are distinct
    HashSet<String> ids = new HashSet<String>();
    HashSet<String> names = new HashSet<String>();
    HashSet<URI> keyFiles = new HashSet<URI>();
    for(Site site : sites) {
      refuseSaltFileSeparators("site ID", site.getSiteID());
      refuseSaltFileSeparators("site name", site.getSiteName());

      if (ids.contains(site.getSiteID())) {
        throw new LinkjaException(String.format("Site IDs must be unique, but '%s' was found more than once.", site.getSiteID()));
      }
      ids.add(site.getSiteID());

      if (names.contains(site.getSiteName())) {
        throw new LinkjaException(String.format("Site names must be unique, but '%s' was found more than once.", site.getSiteName()));
      }
      names.add(site.getSiteName());
    }
  }
}
