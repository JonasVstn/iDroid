// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

/**
 * Photos shared to iDroid ("Send to iOS") are copied into the iOS Files app's Downloads
 * (FilesInbox). iOS does not have to be running. Nothing of its own shows but a toast.
 */
public final class ImportActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            finish();
            return;
        }
        if (Setup.needed(this) || !Device.current(this).ios()) {
            done(R.string.ipa_no_ios);
            return;
        }
        ArrayList<Uri> uris = uris(getIntent());
        if (uris.isEmpty()) {
            done(R.string.photo_failed);
            return;
        }
        Context app = getApplicationContext();
        File home = Device.current(this).home(this);
        // The permission to read the shared files lasts as long as this activity: finish after.
        new Thread(() -> {
            int message = R.string.photo_saved;
            try {
                File container = FilesInbox.container(home);
                if (container == null) message = R.string.photo_no_files;
                else for (Uri u : uris) {
                    try (InputStream in = app.getContentResolver().openInputStream(u)) {
                        if (in == null) throw new IOException("no stream");
                        String name = Installer.displayName(app, u);
                        FilesInbox.add(container, name != null ? name : u.getLastPathSegment(), in);
                    }
                }
            } catch (IOException | RuntimeException e) {
                Log.e("iDroid", "Cannot send photo to iOS", e);
                message = R.string.photo_failed;
            }
            int shown = message;
            runOnUiThread(() -> done(shown));
        }, "iDroid-import").start();
    }

    private void done(int message) {
        Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
        finish();
    }

    /** content: only, so that no sender can name a file of iDroid's own. */
    private static ArrayList<Uri> uris(Intent intent) {
        ArrayList<Uri> out = new ArrayList<>();
        ClipData clip = intent.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) add(out, clip.getItemAt(i).getUri());
        if (out.isEmpty() && Intent.ACTION_SEND.equals(intent.getAction()))
            add(out, intent.getParcelableExtra(Intent.EXTRA_STREAM));
        if (out.isEmpty() && Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            ArrayList<Uri> many = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (many != null) for (Uri u : many) add(out, u);
        }
        return out;
    }

    private static void add(ArrayList<Uri> out, Uri u) {
        if (u != null && "content".equals(u.getScheme()) && !out.contains(u)) out.add(u);
    }
}
