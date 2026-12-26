package org.linkja.saltengine;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.linkja.core.SaltFile;
import org.mockito.Mockito;

import java.io.File;
import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.spi.FileSystemProvider;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SaltFilePermissionsTest {
  private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");
  private static final String PROJECT_NAME = "Test Project";
  private static final String SITES_FILE_NAME = "sites.csv";
  private static final String EXISTING_SALT_FILE_NAME = "existing-salt.txt";
  private static final String INVENTED_PRIVATE_SALT = "0123456789abcdef0123456789abcdef";
  private static final String INVENTED_PROJECT_SALT = "fedcba9876543210fedcba9876543210";

  private static void assumePosix(Path folder) throws IOException {
    Assumptions.assumeTrue(Files.getFileStore(folder).supportsFileAttributeView("posix"));
  }

  private static List<Path> generatedSaltFiles(Path folder, Set<String> ignoredNames) throws IOException {
    try (var stream = Files.list(folder)) {
      return stream
          .filter(path -> !ignoredNames.contains(path.getFileName().toString()))
          .sorted()
          .toList();
    }
  }

  private static SeekableByteChannel stubRejectPosixAttributes(FileSystemProvider provider, Path mockPath) throws IOException {
    SeekableByteChannel channel = Mockito.mock(SeekableByteChannel.class);
    Mockito.when(provider.newByteChannel(Mockito.eq(mockPath), Mockito.anySet(), Mockito.any(FileAttribute[].class)))
        .thenAnswer(invocation -> {
          FileAttribute<?>[] attrs = (FileAttribute<?>[]) invocation.getRawArguments()[2];
          if (attrs != null && attrs.length > 0) {
            throw new UnsupportedOperationException("posix:permissions not supported");
          }
          return channel;
        });
    return channel;
  }

  @Test
  void generate_CreatesSaltFilesWithOwnerOnlyPermissions(@TempDir Path folder) throws Exception {
    assumePosix(folder);
    File sitesFile = Files.writeString(folder.resolve(SITES_FILE_NAME), "001,Test 1\n002,Test 2\n").toFile();

    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);
    engine.generate();

    List<Path> saltFiles = generatedSaltFiles(folder, Set.of(SITES_FILE_NAME));
    assertEquals(2, saltFiles.size());
    for (Path saltPath : saltFiles) {
      assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(saltPath));
      List<String> lines = Files.readAllLines(saltPath);
      assertEquals(1, lines.size());
      assertEquals(SaltFile.NUM_SALT_PARTS, lines.get(0).split(SaltFile.SALT_FILE_DELIMITER, -1).length);
      SaltFile loaded = new SaltFile();
      loaded.load(saltPath.toFile());
      assertEquals(PROJECT_NAME, loaded.getProjectName());
    }
  }

  @Test
  void addSites_CreatesNewSaltFilesWithOwnerOnlyPermissions(@TempDir Path folder) throws Exception {
    assumePosix(folder);
    File sitesFile = Files.writeString(folder.resolve(SITES_FILE_NAME), "003,Test 3\n004,Test 4\n").toFile();
    String existingContent = String.join(",", "001", "Test 1", INVENTED_PRIVATE_SALT, INVENTED_PROJECT_SALT, PROJECT_NAME) + "\n";
    File existingSaltFile = Files.writeString(folder.resolve(EXISTING_SALT_FILE_NAME), existingContent).toFile();

    SaltEngine engine = new SaltEngine();
    engine.setSitesFile(sitesFile);
    engine.setSaltFile(existingSaltFile);
    engine.addSites();

    List<Path> newSaltFiles = generatedSaltFiles(folder, Set.of(SITES_FILE_NAME, EXISTING_SALT_FILE_NAME));
    assertEquals(2, newSaltFiles.size());
    for (Path saltPath : newSaltFiles) {
      assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(saltPath));
    }
    assertEquals(existingContent, Files.readString(existingSaltFile.toPath()));
  }

  @Test
  void generate_PermissionsAreOwnerOnlyBeforeSaltBytesAreWritten(@TempDir Path folder) throws Exception {
    assumePosix(folder);
    File sitesFile = Files.writeString(folder.resolve(SITES_FILE_NAME), "001,Test 1\n002,Test 2\n").toFile();
    AtomicInteger checkedBeforeWrite = new AtomicInteger();

    SaltEngine engine = new SaltEngine() {
      @Override
      protected void saveSaltFile(SaltFile file, File destination) throws Exception {
        Path target = destination.toPath();
        assertEquals(0L, Files.size(target));
        assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(target));
        checkedBeforeWrite.incrementAndGet();
        super.saveSaltFile(file, destination);
      }
    };
    engine.setSitesFile(sitesFile);
    engine.setProjectName(PROJECT_NAME);
    engine.generate();

    assertEquals(2, checkedBeforeWrite.get());
    List<Path> saltFiles = generatedSaltFiles(folder, Set.of(SITES_FILE_NAME));
    assertEquals(2, saltFiles.size());
    for (Path saltPath : saltFiles) {
      assertTrue(Files.size(saltPath) > 0L);
      assertEquals(OWNER_ONLY, Files.getPosixFilePermissions(saltPath));
    }
  }

  @Test
  void createNew_NonPosixFileSystemCreatesFileWithoutPosixAttribute() throws Exception {
    FileSystem fileSystem = Mockito.mock(FileSystem.class);
    FileSystemProvider provider = Mockito.mock(FileSystemProvider.class);
    Path mockPath = Mockito.mock(Path.class);
    Mockito.when(mockPath.getFileSystem()).thenReturn(fileSystem);
    Mockito.when(fileSystem.supportedFileAttributeViews()).thenReturn(Set.of("basic"));
    Mockito.when(fileSystem.provider()).thenReturn(provider);
    SeekableByteChannel channel = stubRejectPosixAttributes(provider, mockPath);

    Path created = OwnerOnlyFile.createNew(mockPath);

    assertSame(mockPath, created);
    Mockito.verify(channel).close();
  }

  @Test
  void createNew_NonPosixFileStoreCreatesFileWithoutPosixAttribute() throws Exception {
    FileSystem fileSystem = Mockito.mock(FileSystem.class);
    FileSystemProvider provider = Mockito.mock(FileSystemProvider.class);
    FileStore fileStore = Mockito.mock(FileStore.class);
    Path mockPath = Mockito.mock(Path.class);
    Path mockParent = Mockito.mock(Path.class);
    Mockito.when(mockPath.getFileSystem()).thenReturn(fileSystem);
    Mockito.when(mockPath.toAbsolutePath()).thenReturn(mockPath);
    Mockito.when(mockPath.getParent()).thenReturn(mockParent);
    Mockito.when(mockParent.getFileSystem()).thenReturn(fileSystem);
    Mockito.when(fileSystem.supportedFileAttributeViews()).thenReturn(Set.of("basic", "posix"));
    Mockito.when(fileSystem.provider()).thenReturn(provider);
    Mockito.when(provider.getFileStore(mockParent)).thenReturn(fileStore);
    Mockito.when(fileStore.supportsFileAttributeView("posix")).thenReturn(false);
    SeekableByteChannel channel = stubRejectPosixAttributes(provider, mockPath);

    Path created = OwnerOnlyFile.createNew(mockPath);

    assertSame(mockPath, created);
    Mockito.verify(fileStore).supportsFileAttributeView("posix");
    Mockito.verify(channel).close();
  }

  @Test
  void createNew_ExistingFileThrowsWithoutChangingContentOrPermissions(@TempDir Path folder) throws Exception {
    Path existing = Files.writeString(folder.resolve("existing.txt"), "keep me\n");
    boolean posix = Files.getFileStore(folder).supportsFileAttributeView("posix");
    Set<PosixFilePermission> originalMode = PosixFilePermissions.fromString("rw-r--r--");
    if (posix) {
      Files.setPosixFilePermissions(existing, originalMode);
    }

    assertThrows(FileAlreadyExistsException.class, () -> OwnerOnlyFile.createNew(existing));
    assertEquals("keep me\n", Files.readString(existing));
    if (posix) {
      assertEquals(originalMode, Files.getPosixFilePermissions(existing));
    }
  }
}
