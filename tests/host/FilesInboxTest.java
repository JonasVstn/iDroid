// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class FilesInboxTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) throws IOException {
        File home = Files.createTempDirectory("filesinbox").toFile();
        check(FilesInbox.container(home) == null, "no container yet");
        File groups = new File(home, "root/private/var/mobile/Containers/Shared/AppGroup");
        File other = new File(groups, "A"), local = new File(groups, "B");
        for (File g : new File[]{other, local}) check(g.mkdirs(), "mkdirs");
        Files.write(new File(other, ".com.apple.mobile_container_manager.metadata.plist").toPath(),
                "group.com.apple.notes".getBytes(StandardCharsets.US_ASCII));
        Files.write(new File(local, ".com.apple.mobile_container_manager.metadata.plist").toPath(),
                "bplist00 group.com.apple.FileProvider.LocalStorage".getBytes(StandardCharsets.US_ASCII));
        check(local.equals(FilesInbox.container(home)), "finds local storage");

        byte[] data = {1, 2, 3};
        File first = FilesInbox.add(local, "../../PXL.dng", new ByteArrayInputStream(data));
        File second = FilesInbox.add(local, "PXL.dng", new ByteArrayInputStream(data));
        File downloads = new File(local, "File Provider Storage/Downloads");
        check(first.equals(new File(downloads, "PXL.dng")), "stays in Downloads");
        check(second.equals(new File(downloads, "PXL 2.dng")), "does not overwrite");
        check(java.util.Arrays.equals(Files.readAllBytes(second.toPath()), data), "bytes");

        try {
            FilesInbox.add(local, "broken.dng", new InputStream() {
                @Override public int read() throws IOException { throw new IOException("cut off"); }
            });
            throw new AssertionError("no error");
        } catch (IOException expected) { }
        check(downloads.list().length == 2, "no partial file listed");
        for (String name : local.list()) check(!name.endsWith(".part"), "no partial file left");

        check(FilesInbox.safeName(".hidden").equals("hidden"), "not hidden");
        check(FilesInbox.safeName("..").equals("photo"), "not a directory");
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) longName.append('é');
        String cut = FilesInbox.safeName(longName + ".dng");
        check(cut.endsWith(".dng") && cut.getBytes(StandardCharsets.UTF_8).length <= 200, "short");
        check(FilesInbox.photoName("A.DNG") && !FilesInbox.photoName("a.ipa"), "photo names");

        File outside = Files.createTempDirectory("outside").toFile();
        Files.move(downloads.toPath(), new File(local, "old").toPath());
        Files.createSymbolicLink(downloads.toPath(), outside.toPath());
        try {
            FilesInbox.add(local, "x.dng", new ByteArrayInputStream(data));
            throw new AssertionError("followed a link");
        } catch (IOException expected) { }
        check(outside.list().length == 0, "nothing written outside");
        System.out.println("FilesInboxTest passed");
    }
}
