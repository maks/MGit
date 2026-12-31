package me.sheimi.sgit.ssh;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.KeyPair;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.UserInfo;

import org.eclipse.jgit.transport.CredentialsProviderUserInfo;
import org.eclipse.jgit.transport.JschConfigSessionFactory;
import org.eclipse.jgit.transport.OpenSshConfig.Host;
import org.eclipse.jgit.util.FS;

import java.io.File;

import me.sheimi.sgit.MGitApplication;
import timber.log.Timber;

/**
 * Custom config for Jsch, including using user-provided private keys and
 * verifying server host keys (see issue #769): keys of unknown hosts are
 * confirmed with the user and stored in the app's known_hosts file, keys of
 * known hosts are checked against it.
 */
public class SGitSessionFactory extends JschConfigSessionFactory {

    @Override
    protected void configure(Host host, Session session) {
        // "ask" makes JSch consult the host key repository and prompt the
        // user (via SshUserInfo) for unknown or changed host keys instead of
        // silently accepting everything.
        session.setConfig("StrictHostKeyChecking", "ask");
        session.setConfig("PreferredAuthentications", "publickey,password");

        // Awful use of App singleton but not really any other way to get hold of a provider that needs
        // to have been initialised with an Android context
        UserInfo userInfo = new CredentialsProviderUserInfo(session, MGitApplication.getJschCredentialsProvider());
        session.setUserInfo(new SshUserInfo(userInfo));
    }


    @Override
    protected JSch createDefaultJSch(FS fs) throws JSchException {
        JSch jsch = new JSch();
        PrivateKeyUtils.migratePrivateKeys();
        File sshDir = PrivateKeyUtils.getPrivateKeyFolder();
        File[] keyFiles = sshDir.listFiles();
        if (keyFiles != null) {
            for (File file : keyFiles) {
                if (SshKnownHosts.FILE_NAME.equals(file.getName())) {
                    // known_hosts lives next to the keys but is not one
                    continue;
                }
                if (!file.isFile()) {
                    continue;
                }
                try {
                    KeyPair kpair = KeyPair.load(jsch, file.getAbsolutePath());
                    jsch.addIdentity(file.getAbsolutePath());
                } catch (JSchException e) {
                    // A stray or corrupted file must not break every SSH
                    // operation; skip it so the remaining keys keep working.
                    Timber.e(e, "Skipping unparseable SSH key file %s", file);
                }
            }
        }
        // Verify server host keys against the app's known_hosts file instead
        // of trusting every key (issue #769).
        SshKnownHosts.ensureFile();
        jsch.setKnownHosts(SshKnownHosts.getFile().getAbsolutePath());
        return jsch;
    }

}
