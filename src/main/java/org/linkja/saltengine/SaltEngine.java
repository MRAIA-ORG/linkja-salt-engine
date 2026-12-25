package org.linkja.saltengine;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.linkja.core.*;
import org.linkja.crypto.Library;

import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
   * @param label What the value is, for the error message (e.g. "site name")
   * @param value The value to check
   * @throws LinkjaException
   */
  private static void refuseSaltFileSeparators(String label, String value) throws LinkjaException {
    for (String[] refused : REFUSED_IN_SALT_FILE_VALUES) {
      if (value.contains(refused[0])) {
        throw new LinkjaException(String.format("The %s '%s' has a %s. The salt file puts its values on one line with commas between them, so a comma, a carriage return or a line feed is not allowed.",
                label, value, refused[1]));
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

  /**
   * Generate the salts for the configured sites
   */
  public void generate() throws Exception {
    Path parentPath = getSiteFileParentPath();
    List<Site> sites = loadSites(this.sitesFile);
    validateSites(sites);
    String projectToken = generateToken();
    for (Site site : sites) {
      generateSaltFile(site, generateToken(), projectToken, this.projectName, parentPath);
    }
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

    for (Site site : sites) {
      generateSaltFile(site, generateToken(), projectToken, projectName, parentPath);
    }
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

  private void generateSaltFile(Site site, String privateToken, String projectToken, String projectName, Path parentPath) throws Exception {
    SaltFile file = new SaltFile();
    file.setSite(site);
    file.setPrivateSalt(privateToken);
    file.setProjectSalt(projectToken);
    file.setProjectName(projectName);

    File encryptedSaltFile = Paths.get(parentPath.toString(), file.getSaltFileName(file.getProjectName(), site.getSiteID())).toFile();
    file.save(encryptedSaltFile);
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
