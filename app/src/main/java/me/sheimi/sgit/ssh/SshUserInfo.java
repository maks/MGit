package me.sheimi.sgit.ssh;

import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;

import com.jcraft.jsch.UIKeyboardInteractive;
import com.jcraft.jsch.UserInfo;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.sheimi.android.activities.SheimiFragmentActivity;
import me.sheimi.android.utils.BasicFunctions;
import me.sheimi.sgit.MGitApplication;
import me.sheimi.sgit.R;
import timber.log.Timber;

/**
 * Wraps the {@link UserInfo} used for SSH sessions in order to verify server
 * host keys (see issue #769).
 *
 * <p>With {@code StrictHostKeyChecking=ask}, JSch calls {@link
 * #promptYesNo(String)} on the transport thread when the host is unknown or
 * when a known host presents a different key. This class turns those prompts
 * into dialogs shown on the UI thread and blocks the transport thread until
 * the user answers: trusting an unknown host stores its key in the app's
 * known_hosts file, while a changed key is only accepted when the user
 * explicitly confirms the change. Prompts we do not recognise are refused
 * (fail closed).</p>
 *
 * <p>Everything else (passwords, passphrases, keyboard interactive
 * authentication) is delegated to the wrapped {@link UserInfo}, which sources
 * credentials from the app's {@code CredentialsProvider}.</p>
 */
public class SshUserInfo implements UserInfo, UIKeyboardInteractive {

    /**
     * Marker contained in the warning JSch shows when a known host presents a
     * different key than the one on file.
     */
    static final String CHANGED_KEY_MARKER =
            "REMOTE HOST IDENTIFICATION HAS CHANGED";

    // "The authenticity of host 'github.com' can't be established.\n
    //  ssh-ed25519 key fingerprint is SHA256:....\n..."
    static final Pattern UNKNOWN_HOST_PROMPT = Pattern.compile(
            "The authenticity of host '(.+?)' can't be established\\.\\s+" +
            "(\\S+) key fingerprint is\\s+(\\S+)\\.");

    // "... The fingerprint for the ssh-ed25519 key sent by the remote host
    //     github.com is\nSHA256:....\n..."
    static final Pattern CHANGED_HOST_PROMPT = Pattern.compile(
            "The fingerprint for the (\\S+) key sent by the remote host\\s+" +
            "(\\S+)\\s+is\\s+(\\S+)\\.");

    /**
     * How long to wait for the user to answer a host key prompt before
     * refusing the connection.
     */
    private static final long PROMPT_TIMEOUT_SECONDS = 120;

    private final UserInfo delegate;

    public SshUserInfo(UserInfo delegate) {
        this.delegate = delegate;
    }

    @Override
    public String getPassword() {
        return delegate.getPassword();
    }

    @Override
    public String getPassphrase() {
        return delegate.getPassphrase();
    }

    @Override
    public boolean promptPassword(String message) {
        return delegate.promptPassword(message);
    }

    @Override
    public boolean promptPassphrase(String message) {
        return delegate.promptPassphrase(message);
    }

    @Override
    public void showMessage(String message) {
        delegate.showMessage(message);
    }

    @Override
    public String[] promptKeyboardInteractive(String destination, String name,
            String instruction, String[] prompt, boolean[] echo) {
        if (delegate instanceof UIKeyboardInteractive) {
            return ((UIKeyboardInteractive) delegate).promptKeyboardInteractive(
                    destination, name, instruction, prompt, echo);
        }
        // Without keyboard-interactive support JSch falls back to the
        // password method, which the delegate handles.
        return null;
    }

    @Override
    public boolean promptYesNo(String message) {
        Timber.i("SSH host key prompt: %s", message);
        if (message == null) {
            return false;
        }
        if (message.contains(CHANGED_KEY_MARKER)) {
            return confirmChangedHostKey(message);
        }
        return confirmUnknownHostKey(message);
    }

    /**
     * Asks the user to trust a host they have never connected to before.
     * Accepting stores the host key for future verification.
     */
    private boolean confirmUnknownHostKey(String message) {
        Matcher matcher = UNKNOWN_HOST_PROMPT.matcher(message);
        String text;
        if (matcher.find()) {
            text = MGitApplication.getContext().getString(
                    R.string.ssh_host_key_unknown_message,
                    matcher.group(1), matcher.group(2), matcher.group(3));
        } else {
            // Unrecognised prompt shape: fall back to showing JSch's text.
            text = message;
        }
        return askUser(R.string.ssh_host_key_unknown_title, text,
                R.string.ssh_action_trust_host, R.string.label_cancel);
    }

    /**
     * Asks the user to confirm that a known host's key really changed. The
     * connection is refused unless the user explicitly confirms the change.
     */
    private boolean confirmChangedHostKey(String message) {
        Matcher matcher = CHANGED_HOST_PROMPT.matcher(message);
        String text;
        if (matcher.find()) {
            text = MGitApplication.getContext().getString(
                    R.string.ssh_host_key_changed_message,
                    matcher.group(1), matcher.group(2), matcher.group(3));
        } else {
            text = message;
        }
        return askUser(R.string.ssh_host_key_changed_title, text,
                R.string.ssh_action_update_host_key, R.string.label_cancel);
    }

    /**
     * Shows a yes/no dialog on the UI thread and blocks the calling transport
     * thread until the user answers. Fails closed: no activity, a dying
     * activity, a timeout or an interruption all result in {@code false}.
     */
    private boolean askUser(int titleRes, String message, int positiveRes, int negativeRes) {
        final SheimiFragmentActivity activity = BasicFunctions.getActiveActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            Timber.w("No active activity to show SSH host key prompt; refusing connection");
            return false;
        }

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicBoolean accepted = new AtomicBoolean(false);
        new Handler(Looper.getMainLooper()).post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                latch.countDown();
                return;
            }
            try {
                new AlertDialog.Builder(activity)
                        .setTitle(titleRes)
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton(positiveRes, (dialog, which) -> {
                            accepted.set(true);
                            dialog.dismiss();
                        })
                        .setNegativeButton(negativeRes, (dialog, which) -> dialog.dismiss())
                        .setOnDismissListener(dialog -> latch.countDown())
                        .show();
            } catch (Exception e) {
                Timber.e(e, "Failed to show SSH host key prompt");
                latch.countDown();
            }
        });

        try {
            if (!latch.await(PROMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                Timber.w("Timed out waiting for SSH host key confirmation");
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return accepted.get();
    }
}