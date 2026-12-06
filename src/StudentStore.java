import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;

final class StudentStore {
    enum FileType {
        CLASSES("classes","class_id|instructor_id|class_name|discipline|class_date|start_time|end_time|location|capacity|fee|status"),
        BOOKINGS("bookings","booking_id|student_id|class_id|booking_datetime|status"),
        PAYMENTS("payments","payment_id|booking_id|amount|payment_datetime|payment_method|status"),
        ATTENDANCE("attendance","attendance_id|booking_id|officer_id|attendance_status|recorded_datetime|updated_datetime"),
        RATINGS("ratings","rating_id|booking_id|rating_score|comment|rating_datetime");
        final String name, header;
        FileType(String name, String header) { this.name = name; this.header = header; }
    }
    final Path directory;
    StudentStore(Path directory) { this.directory = directory; }
    Path path(FileType type) { return directory.resolve(type.name + ".txt"); }
    List<String[]> read(FileType type) throws IOException {
        List<String> lines = Files.readAllLines(path(type));
        if (lines.isEmpty() || !lines.getFirst().equals(type.header))
            throw new IOException("Unexpected header in " + path(type));
        List<String[]> rows = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) continue;
            String[] row = lines.get(i).split("\\|", -1);
            if (row.length != type.header.split("\\|").length || row[0].isBlank() || !ids.add(row[0]))
                throw new IOException("Invalid or duplicate record at " + path(type) + " line " + (i+1));
            rows.add(row);
        }
        return rows;
    }
    void save(FileType type, List<String[]> rows) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(type.header);
        for (String[] row : rows) lines.add(String.join("|", row));
        Path tmp = Files.createTempFile(directory, "student-", ".tmp");
        try {
            Files.write(tmp, lines);
            Files.move(tmp, path(type), ATOMIC_MOVE, REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    interface Change { void run() throws IOException; }
    void transaction(Change change) throws IOException {
        try (FileChannel channel = FileChannel.open(directory.resolve(".student.lock"), CREATE, WRITE);
             FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Student records are busy. Try again.");
            change.run();
        } catch (OverlappingFileLockException e) { throw new IOException("Student records are busy. Try again."); }
    }
}
