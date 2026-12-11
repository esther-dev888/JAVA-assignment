import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.spec.KeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Authenticates users against users.txt using the same PBKDF2-HMAC-SHA256 scheme as UserService. */
public final class AuthService {

    private static final int PBKDF2_ITERATIONS = 120_000;
    private static final int KEY_LENGTH_BITS = 256;

    public record AuthenticatedUser(
            String userId,
            String username,
            String fullName,
            String role,
            String email,
            String phoneNumber,
            String status) {

        public String roleDisplayName() {
            return switch (role) {
                case "MANAGER" -> "Manager";
                case "ADMINISTRATOR" -> "Administrator";
                case "STUDENT" -> "Student";
                case "INSTRUCTOR" -> "Instructor";
                case "FACILITIES_OFFICER" -> "Facilities Officer";
                case "ATTENDANCE_OFFICER" -> "Attendance Officer";
                default -> role;
            };
        }
    }

    private final UserStore store;

    public AuthService(Path dataDirectory) throws IOException {
        this.store = new UserStore(dataDirectory);
    }

    public AuthenticatedUser authenticate(String username, char[] password)
            throws IOException, GeneralSecurityException {
        String cleanUsername = username == null ? "" : username.strip();
        if (cleanUsername.isEmpty() || password == null || password.length == 0) {
            throw new IllegalArgumentException("Please enter both username and password.");
        }

        try {
            List<String[]> users = store.readAll();
            for (String[] row : users) {
                if (!row[1].equalsIgnoreCase(cleanUsername)) {
                    continue;
                }
                if (!"ACTIVE".equalsIgnoreCase(row[8])) {
                    throw new IllegalArgumentException("This account is inactive. Please contact an administrator.");
                }
                byte[] salt = Base64.getDecoder().decode(row[3]);
                byte[] expectedHash = Base64.getDecoder().decode(row[2]);
                byte[] actualHash = hashPassword(password, salt);

                if (MessageDigest.isEqual(expectedHash, actualHash)) {
                    return new AuthenticatedUser(
                            row[0], row[1], row[4], row[5], row[6], row[7], row[8]);
                }
                throw new IllegalArgumentException("Invalid username or password.");
            }
            throw new IllegalArgumentException("Invalid username or password.");
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }

    private static byte[] hashPassword(char[] password, byte[] salt)
            throws GeneralSecurityException {
        KeySpec spec = new PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        return factory.generateSecret(spec).getEncoded();
    }
}
