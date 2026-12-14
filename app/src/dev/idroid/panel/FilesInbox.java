// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Photos from Android into the iOS Files app: "On My iPhone" is a directory of the app group
 * group.com.apple.FileProvider.LocalStorage, and a file put in its Downloads folder is listed there.
 */
final class FilesInbox {
    private static final String GROUP = "group.com.apple.FileProvider.LocalStorage";
    private static final int NAME_BYTES = 200;

    private FilesInbox() { }

    static boolean photoName(String name) {
        return name.toLowerCase(Locale.ROOT).matches("(?s).*\\.(dng|arw|jpe?g|heic|heif|png|tiff?)");
    }

    /** The local storage's app group container under an iOS home, or null before iOS has made it. */
    static File container(File home) throws IOException {
        File[] groups = new File(home, "root/private/var/mobile/Containers/Shared/AppGroup").listFiles();
        if (groups != null) for (File group : groups) {
            File metadata = new File(group, ".com.apple.mobile_container_manager.metadata.plist");
            if (!metadata.isFile() || metadata.length() > 65536) continue;
            // A binary property list keeps an ASCII string as its bytes.
            String record = new String(Files.readAllBytes(metadata.toPath()), StandardCharsets.ISO_8859_1);
            if (record.contains(GROUP)) return group;
        }
        return null;
    }

    /** A plain file name: no directories, not hidden, short enough for the file system. */
    static String safeName(String name) {
        if (name == null) name = "";
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "").replaceFirst("^[. ]+", "");
        if (name.isEmpty()) return "photo";
        int dot = name.lastIndexOf('.');
        String ext = dot > 0 && name.length() - dot <= 8 ? name.substring(dot) : "";
        String stem = name.substring(0, name.length() - ext.length());
        while ((stem + ext).getBytes(StandardCharsets.UTF_8).length > NAME_BYTES)
            stem = stem.substring(0, stem.offsetByCodePoints(stem.length(), -1));
        return stem + ext;
    }

    /** Copies `in` into Downloads under a name not yet taken, appearing there only when whole. */
    static synchronized File add(File container, String name, InputStream in) throws IOException {
        File storage = new File(container, "File Provider Storage");
        File downloads = new File(storage, "Downloads");
        // iOS apps can write here: do not follow a link they put in the way.
        if (Files.isSymbolicLink(storage.toPath()) || Files.isSymbolicLink(downloads.toPath()))
            throw new IOException("Downloads is a link");
        Files.createDirectories(downloads.toPath());
        File part = new File(container, ".idroid-" + UUID.randomUUID() + ".part");
        try {
            Files.copy(in, part.toPath());
            String safe = safeName(name);
            int dot = safe.lastIndexOf('.');
            String stem = dot > 0 ? safe.substring(0, dot) : safe, ext = dot > 0 ? safe.substring(dot) : "";
            File target = new File(downloads, safe);
            for (int n = 2; Files.exists(target.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS); n++)
                target = new File(downloads, stem + " " + n + ext);
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return target;
        } finally {
            Files.deleteIfExists(part.toPath());
        }
    }
}
