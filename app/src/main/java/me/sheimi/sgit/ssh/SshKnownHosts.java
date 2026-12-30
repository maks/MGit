package me.sheimi.sgit.ssh;

import java.io.File;
import java.io.IOException;

import me.sheimi.android.utils.FsUtils;
import timber.log.Timber;

/**
 * Location of the known_hosts file used to verify SSH server host keys
 * (see issue #769). Keys accepted by the user are persisted here so that
 * subsequent connections are checked against them instead of being trusted
 * blindly.
 */
public final class SshKnownHosts {

    public static final String FILE_NAME = "known_hosts";

    private SshKnownHosts() {
    }

    /**
     * The known_hosts file inside the app's private ssh directory, next to
     * the user's private keys.
     */
    public static File getFile() {
        return new File(FsUtils.getInternalDir("ssh"), FILE_NAME);
    }

    /**
     * Makes sure the known_hosts file exists. JSch's KnownHosts implementation
     * asks the user whether to create the file when it is missing, which makes
     * no sense for a file MGit manages itself, so we create it up front.
     */
    public static void ensureFile() {
        File file = getFile();
        File dir = file.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            Timber.w("Could not create directory %s", dir);
        }
        if (!file.exists()) {
            try {
                if (!file.createNewFile()) {
                    Timber.w("Could not create %s", file);
                }
            } catch (IOException e) {
                Timber.e(e, "Could not create %s", file);
            }
        }
    }
}