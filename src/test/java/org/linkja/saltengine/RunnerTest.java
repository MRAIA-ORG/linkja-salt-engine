package org.linkja.saltengine;

import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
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
