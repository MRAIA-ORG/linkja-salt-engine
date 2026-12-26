package org.linkja.saltengine;

import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RunnerTest {
  private static String captureStdOut(Runnable action) {
    PrintStream original = System.out;
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
      System.setOut(capture);
      action.run();
    } finally {
      System.setOut(original);
    }
    return buffer.toString(StandardCharsets.UTF_8);
  }

  private record RunResult(int exitCode, String output) {}

  private static RunResult runWithArgs(String... args) {
    AtomicInteger exitCode = new AtomicInteger();
    String output = captureStdOut(() -> exitCode.set(Runner.run(args)));
    return new RunResult(exitCode.get(), output);
  }

  @Test
  void setUpCommandLine_SaltFileOptionUsesSaltFileWording() {
    Options options = Runner.setUpCommandLine();
    Option saltFile = options.getOption("saltFile");

    assertNotNull(saltFile);
    String description = saltFile.getDescription();
    assertTrue(description.contains("salt file"));
    assertFalse(description.toLowerCase(Locale.ROOT).contains("encrypted salt file"));
  }

  @Test
  void displayUsage_UsesSaltFileWording() {
    String output = captureStdOut(Runner::displayUsage);

    assertTrue(output.contains("salt file"));
    assertFalse(output.toLowerCase(Locale.ROOT).contains("encrypted salt file"));
  }

  private static String readPomVersion() throws Exception {
    Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(Path.of("pom.xml").toFile());
    NodeList children = doc.getDocumentElement().getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      if ("version".equals(children.item(i).getNodeName())) {
        return children.item(i).getTextContent().trim();
      }
    }
    throw new IllegalStateException("Missing project version in pom.xml");
  }

  @Test
  void displayUsage_UsesVersionedJarName() throws Exception {
    String output = captureStdOut(Runner::displayUsage);
    String expectedJar = "SaltEngine-0.5-jar-with-dependencies.jar";

    assertEquals("SaltEngine-" + readPomVersion() + "-jar-with-dependencies.jar", expectedJar);
    assertTrue(output.contains(expectedJar));
    assertFalse(output.contains("SaltEngine.jar"));
  }

  @Test
  void displayVersion_PrintsVersionAndLibrarySignature() {
    String output = captureStdOut(Runner::displayVersion);
    String[] lines = output.split("\\R");

    assertEquals(2, lines.length);
    assertTrue(lines[0].startsWith("linkja-salt-engine v"));
    assertTrue(lines[1].startsWith("linkja-crypto signature: "));
    String signature = lines[1].substring("linkja-crypto signature: ".length()).trim();
    assertFalse(signature.isEmpty());
  }

  @Test
  void run_AddSitesWithoutParametersPrintsUsageWithoutNull() {
    RunResult result = runWithArgs("--addSites");

    assertEquals(1, result.exitCode());
    assertTrue(result.output().contains("Usage: java -jar SaltEngine-0.5-jar-with-dependencies.jar"));
    assertTrue(result.output().contains("Please specify --siteFile for --addSites"));
    assertFalse(result.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void run_AddSitesMissingSaltFilePrintsUsageWithoutNull() {
    RunResult result = runWithArgs("--addSites", "--siteFile", "src/test/resources/valid-sites-file.csv");

    assertEquals(1, result.exitCode());
    assertTrue(result.output().contains("Usage: java -jar SaltEngine-0.5-jar-with-dependencies.jar"));
    assertTrue(result.output().contains("Please specify --saltFile for --addSites"));
    assertFalse(result.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void run_AddSitesMissingSiteFilePrintsUsageWithoutNull() {
    RunResult result = runWithArgs("--addSites", "--saltFile", "existing-salt.txt");

    assertEquals(1, result.exitCode());
    assertTrue(result.output().contains("Usage: java -jar SaltEngine-0.5-jar-with-dependencies.jar"));
    assertTrue(result.output().contains("Please specify --siteFile for --addSites"));
    assertFalse(result.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void run_GenerateProjectMissingSiteFilePrintsUsageWithoutNull() {
    RunResult result = runWithArgs("--generateProject", "--projectName", "TestProject");

    assertEquals(1, result.exitCode());
    assertTrue(result.output().contains("Usage: java -jar SaltEngine-0.5-jar-with-dependencies.jar"));
    assertTrue(result.output().contains("Please specify --siteFile for --generateProject"));
    assertFalse(result.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void run_GenerateProjectWithoutParametersKeepsProjectNameMessage() {
    RunResult result = runWithArgs("--generateProject");

    assertEquals(1, result.exitCode());
    assertTrue(result.output().contains("Usage: java -jar SaltEngine-0.5-jar-with-dependencies.jar"));
    assertTrue(result.output().contains("You must set a project name that is at least 1 non-whitespace character long"));
    assertFalse(result.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void run_BlankFileParameterPrintsMissingOptionMessage() {
    RunResult blankSite = runWithArgs("--addSites", "--siteFile", "   ");

    assertEquals(1, blankSite.exitCode());
    assertTrue(blankSite.output().contains("Please specify --siteFile for --addSites"));
    assertFalse(blankSite.output().toLowerCase(Locale.ROOT).contains("null"));

    RunResult blankSalt = runWithArgs("--addSites", "--siteFile", "src/test/resources/valid-sites-file.csv", "--saltFile", "   ");

    assertEquals(1, blankSalt.exitCode());
    assertTrue(blankSalt.output().contains("Please specify --saltFile for --addSites"));
    assertFalse(blankSalt.output().toLowerCase(Locale.ROOT).contains("null"));
  }

  @Test
  void printErrorMessage_SkipsNullAndBlankMessages() {
    assertEquals("", captureStdOut(() -> Runner.printErrorMessage(null)));
    assertEquals("", captureStdOut(() -> Runner.printErrorMessage("   ")));

    String nonBlank = captureStdOut(() -> Runner.printErrorMessage("Problem found"));
    assertTrue(nonBlank.contains("Problem found"));
    assertFalse(nonBlank.toLowerCase(Locale.ROOT).contains("null"));
  }
}
