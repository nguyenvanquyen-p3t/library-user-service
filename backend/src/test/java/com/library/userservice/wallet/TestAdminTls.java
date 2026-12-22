package com.library.userservice.wallet;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.UUID;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/** Chứng thư tự ký chỉ được tin cậy trong test Admin, không thay truststore mặc định của JVM. */
final class TestAdminTls {
    private TestAdminTls() {}

    static SSLContext create() {
        try {
            var directory = Files.createTempDirectory("admin-https-");
            var store = directory.resolve("admin.p12");
            try {
                String password = UUID.randomUUID().toString();
                var bin = Path.of(System.getProperty("java.home"), "bin");
                var keytool = bin.resolve(Files.exists(bin.resolve("keytool.exe")) ? "keytool.exe" : "keytool");
                var command = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", "admin",
                        "-keystore", store.toString(), "-storetype", "PKCS12", "-storepass:env", "TEST_STORE_PASSWORD",
                        "-keyalg", "EC", "-dname", "CN=localhost", "-ext", "SAN=ip:127.0.0.1", "-validity", "1");
                command.environment().put("TEST_STORE_PASSWORD", password);
                if (command.inheritIO().start().waitFor() != 0) throw new IllegalStateException("Lỗi keytool");
                var keys = KeyStore.getInstance(store.toFile(), password.toCharArray());
                var km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                km.init(keys, password.toCharArray());
                var tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tm.init(keys);
                var context = SSLContext.getInstance("TLS");
                context.init(km.getKeyManagers(), tm.getTrustManagers(), null);
                return context;
            } finally {
                Files.deleteIfExists(store);
                Files.deleteIfExists(directory);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Không tạo được chứng thư Admin giả lập", ex);
        }
    }
}
