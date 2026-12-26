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
}
