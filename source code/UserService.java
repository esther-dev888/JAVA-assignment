
import java.io.IOException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class UserService {

    private final UserStore store;
    private final SecureRandom random = new SecureRandom();

    public UserService(UserStore store) {
        this.store = store;
    }

    public List<String[]> getUsers(String role) throws IOException {
        List<String[]> result = new ArrayList<>();

        for (String[] user : store.readAll()) {
            if (role == null || user[5].equals(role)) {
                result.add(user);
            }
        }

        return result;
    }

    public void addUser(String role, String username, String password,
                        String fullName, String email, String phone)
            throws Exception {

        if (username.isBlank() || password.isBlank()
                || fullName.isBlank()) {
            throw new IllegalArgumentException(
                    "Username, password and full name are required.");
        }

        if (username.contains("|") || fullName.contains("|")
                || email.contains("|") || phone.contains("|")) {
            throw new IllegalArgumentException(
                    "The | character is not allowed.");
        }

        String prefix = getPrefix(role);
        List<String[]> users = store.readAll();

        for (String[] user : users) {
            if (user[1].equalsIgnoreCase(username)) {
                throw new IllegalArgumentException(
                        "This username already exists.");
            }
        }

        String id = generateId(users, prefix);

        byte[] salt = new byte[16];
        random.nextBytes(salt);

        String saltText = Base64.getEncoder().encodeToString(salt);
        String hash = hashPassword(password, salt);

        String[] newUser = {
            id, username, hash, saltText, fullName,
            role, email, phone, "ACTIVE"
        };

        users.add(newUser);
        store.saveAll(users);
    }

    public void updateUser(String id, String fullName,
                           String email, String phone,
                           String status) throws IOException {

        List<String[]> users = store.readAll();
        boolean found = false;

        for (String[] user : users) {
            if (user[0].equals(id)) {
                user[4] = fullName;
                user[6] = email;
                user[7] = phone;
                user[8] = status;
                found = true;
                break;
            }
        }

        if (!found) {
            throw new IllegalArgumentException("User not found.");
        }

        store.saveAll(users);
    }

    public void deleteUser(String id) throws IOException {
        List<String[]> users = store.readAll();

        boolean removed = users.removeIf(user -> user[0].equals(id));

        if (!removed) {
            throw new IllegalArgumentException("User not found.");
        }

        store.saveAll(users);
    }

    public List<String[]> searchUsers(String keyword, String role)
            throws IOException {

        List<String[]> result = new ArrayList<>();
        String search = keyword.toLowerCase();

        for (String[] user : store.readAll()) {
            boolean matchesRole =
                    role == null || user[5].equals(role);

            boolean matchesText =
                    user[0].toLowerCase().contains(search)
                    || user[1].toLowerCase().contains(search)
                    || user[4].toLowerCase().contains(search);

            if (matchesRole && matchesText) {
                result.add(user);
            }
        }

        return result;
    }

    private String getPrefix(String role) {
        switch (role) {
            case "MANAGER": return "MGR";
            case "ADMINISTRATOR": return "ADM";
            case "STUDENT": return "STU";
            case "INSTRUCTOR": return "INS";
            case "FACILITIES_OFFICER": return "FAC";
            case "ATTENDANCE_OFFICER": return "ATT";
            default: throw new IllegalArgumentException("Invalid role.");
        }
    }

    private String generateId(List<String[]> users, String prefix) {
        int highest = 0;

        for (String[] user : users) {
            if (user[0].startsWith(prefix)) {
                try {
                    int number = Integer.parseInt(user[0].substring(3));
                    highest = Math.max(highest, number);
                } catch (NumberFormatException ignored) {
                }
            }
        }

        return prefix + String.format("%03d", highest + 1);
    }

    private String hashPassword(String password, byte[] salt)
            throws Exception {

        KeySpec spec = new PBEKeySpec(
                password.toCharArray(), salt, 120000, 256);

        SecretKeyFactory factory =
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");

        byte[] hash = factory.generateSecret(spec).getEncoded();

        return Base64.getEncoder().encodeToString(hash);
    }
}
