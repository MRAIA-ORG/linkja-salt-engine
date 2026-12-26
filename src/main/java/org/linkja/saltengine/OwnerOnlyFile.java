package org.linkja.saltengine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Creates a new file with owner-only permissions (0600) on POSIX file systems,
 * falling back to plain file creation on non-POSIX file systems such as Windows.
 */
final class OwnerOnlyFile {
  static final Set<PosixFilePermission> OWNER_ONLY_PERMISSIONS =
      Collections.unmodifiableSet(EnumSet.of(
          PosixFilePermission.OWNER_READ,
          PosixFilePermission.OWNER_WRITE));

  private static final FileAttribute<Set<PosixFilePermission>> OWNER_ONLY_ATTRIBUTE =
      PosixFilePermissions.asFileAttribute(OWNER_ONLY_PERMISSIONS);

  private OwnerOnlyFile() {}

  static Path createNew(Path target) throws IOException {
    if (supportsPosixPermissions(target)) {
      return Files.createFile(target, OWNER_ONLY_ATTRIBUTE);
    }
    return Files.createFile(target);
  }

  static boolean supportsPosixPermissions(Path target) throws IOException {
    if (!target.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      return false;
    }
    Path parent = target.toAbsolutePath().getParent();
    return parent != null && Files.getFileStore(parent).supportsFileAttributeView("posix");
  }
}
