
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class UserStore {

    private static final String HEADER =
        "user_id|username|password_hash|password_salt|full_name|role|email|phone_number|status";

    private final Path file;

    public UserStore(Path dataDirectory) throws IOException {
        Files.createDirectories(dataDirectory);

        file = dataDirectory.resolve("users.txt");

        if (!Files.exists(file)) {
            Files.writeString(file, HEADER + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        }
    }

    public List<String[]> readAll() throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);

        if (lines.isEmpty() || !lines.get(0).equals(HEADER)) {
            throw new IOException("Invalid users.txt header.");
        }

        List<String[]> users = new ArrayList<>();

        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) {
                continue;
            }

            String[] fields = lines.get(i).split("\\|", -1);

            if (fields.length != 9) {
                throw new IOException("Invalid user record at line " + (i + 1));
            }

            users.add(fields);
        }

        return users;
    }

    public void saveAll(List<String[]> users) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);

        for (String[] user : users) {
            if (user.length != 9) {
                throw new IOException("A user record must have 9 fields.");
            }

            for (String field : user) {
                if (field == null || field.contains("|")
                        || field.contains("\n") || field.contains("\r")) {
                    throw new IOException("Invalid character in user record.");
                }
            }

            lines.add(String.join("|", user));
        }

        Files.write(file, lines, StandardCharsets.UTF_8);
    }
}
