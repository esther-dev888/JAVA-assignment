import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/** Data access and input checks shared by the Instructor and Facilities Officer services. */
abstract class InsFacService {
    protected final AcademyData data;
    protected final String userId;

    protected InsFacService(Path directory, String userId, String idPrefix) {
        if (userId == null || !userId.matches(idPrefix + "[0-9]{3,}")) {
            throw new IllegalArgumentException("Expected an ID starting with " + idPrefix + ".");
        }
        this.data = new AcademyData(directory);
        this.userId = userId;
    }

    LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    protected final InsFacDomain.FacilityIssue facilityIssue(String id) {
        InsFacDomain.FacilityIssue issue = data.issues.find(id);
        require(issue != null, "This facility report could not be found.");
        return issue;
    }

    protected static String requiredText(String value, String label, int limit) {
        String checked = optionalText(value, label, limit);
        require(!checked.isEmpty(), "Enter " + label.toLowerCase(Locale.ROOT) + ".");
        return checked;
    }

    /** The shared format stores one record per line, so | and line breaks are not accepted. */
    protected static String optionalText(String value, String label, int limit) {
        String checked = value == null ? "" : value.strip();
        require(checked.length() <= limit, label + " must be " + limit + " characters or fewer.");
        require(!checked.contains("|"), label + " cannot contain the | character.");
        require(checked.codePoints().noneMatch(c -> Character.isISOControl(c) || c == 0x2028 || c == 0x2029),
                label + " must be on one line.");
        return checked;
    }

    protected static void require(boolean condition, String message) {
        if (!condition) {
            throw new InsFacDomain.ValidationException(message);
        }
    }

    /** The shared text files used by the Instructor and Facilities Officer roles. */
    static final class AcademyData {
        final TextTable<InsFacDomain.TrainingClass> classes;
        final TextTable<InsFacDomain.Booking> bookings;
        final TextTable<InsFacDomain.InstructorRating> ratings;
        final TextTable<InsFacDomain.FacilityIssue> issues;
        final TextTable<InsFacDomain.Equipment> equipment;
        private final Path directory;

        AcademyData(Path directory) {
            this.directory = directory;
            classes = new TextTable<>(directory, "classes.txt", "CLS",
                    "class_id|instructor_id|class_name|discipline|class_date|start_time|end_time|location|capacity|fee|status",
                    f -> new InsFacDomain.TrainingClass(f[0], f[1], f[2], f[3], InsFacDomain.Formats.parseDate(f[4]),
                            InsFacDomain.Formats.parseTime(f[5]), InsFacDomain.Formats.parseTime(f[6]), f[7], Integer.parseInt(f[8]),
                            new BigDecimal(f[9]), InsFacDomain.ClassStatus.valueOf(f[10])),
                    c -> new String[]{c.id(), c.instructorId(), c.title(), c.discipline(),
                            InsFacDomain.Formats.storedDate(c.date()), InsFacDomain.Formats.storedTime(c.startTime()),
                            InsFacDomain.Formats.storedTime(c.endTime()), c.room(), Integer.toString(c.capacity()),
                            c.fee().toPlainString(), c.status().name()});

            bookings = new TextTable<>(directory, "bookings.txt", "BKG",
                    "booking_id|student_id|class_id|booking_datetime|status",
                    f -> new InsFacDomain.Booking(f[0], f[1], f[2], InsFacDomain.Formats.parseDateTime(f[3]),
                            InsFacDomain.BookingStatus.valueOf(f[4])),
                    AcademyData::readOnly);

            ratings = new TextTable<>(directory, "ratings.txt", "RTG",
                    "rating_id|booking_id|rating_score|comment|rating_datetime",
                    f -> new InsFacDomain.InstructorRating(f[0], f[1], Integer.parseInt(f[2]), f[3],
                            InsFacDomain.Formats.parseDateTime(f[4])),
                    AcademyData::readOnly);

            issues = new TextTable<>(directory, "facility_issues.txt", "ISS",
                    "issue_id|instructor_id|officer_id|issue_title|description|location|reported_datetime|status|resolution_notes|updated_datetime",
                    f -> new InsFacDomain.FacilityIssue(f[0], f[1], f[2], f[3], f[4], f[5],
                            InsFacDomain.Formats.parseDateTime(f[6]), InsFacDomain.IssueStatus.valueOf(f[7]), f[8],
                            InsFacDomain.Formats.parseDateTime(f[9])),
                    i -> new String[]{i.id(), i.instructorId(), i.officerId(), i.title(), i.description(),
                            i.location(), InsFacDomain.Formats.storedDateTime(i.reportedAt()), i.status().name(),
                            i.resolutionNotes(), InsFacDomain.Formats.storedDateTime(i.updatedAt())});

            equipment = new TextTable<>(directory, "equipment.txt", "EQP",
                    "equipment_id|equipment_name|category|quantity|description|updated_datetime",
                    f -> new InsFacDomain.Equipment(f[0], f[1], f[2], Integer.parseInt(f[3]), f[4],
                            InsFacDomain.Formats.parseDateTime(f[5])),
                    e -> new String[]{e.id(), e.name(), e.category(), Integer.toString(e.quantity()),
                            e.description(), InsFacDomain.Formats.storedDateTime(e.updatedAt())});
        }

        /** Runs one change while holding the same lock file that the Student and Attendance roles use. */
        void transaction(Runnable change) {
            try (FileChannel channel = FileChannel.open(directory.resolve(".student.lock"), CREATE, WRITE);
                 FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    throw busy();
                }
                change.run();
            } catch (OverlappingFileLockException error) {
                throw busy();
            } catch (IOException error) {
                throw new UncheckedIOException("Could not open the data folder.", error);
            }
        }

        private static InsFacDomain.ValidationException busy() {
            return new InsFacDomain.ValidationException("Shared records are busy. Try again.");
        }

        private static String[] readOnly(InsFacDomain.Entry entry) {
            throw new UnsupportedOperationException("This file is written by another role.");
        }
    }

    /** One text file in the shared format: a header line, then one |-separated record per line. */
    static final class TextTable<T extends InsFacDomain.Entry> {
        private final Path path;
        private final String prefix;
        private final String header;
        private final Function<String[], T> parse;
        private final Function<T, String[]> fields;

        TextTable(Path directory, String filename, String prefix, String header,
                  Function<String[], T> parse, Function<T, String[]> fields) {
            this.path = directory.resolve(filename);
            this.prefix = prefix;
            this.header = header;
            this.parse = parse;
            this.fields = fields;
        }

        /** Reads the file every time, so changes saved by the other roles are always included. */
        List<T> all() {
            List<String> lines;
            try {
                lines = Files.readAllLines(path);
            } catch (IOException error) {
                throw failure("Could not read " + path.getFileName() + ".", error);
            }
            if (lines.isEmpty() || !lines.get(0).equals(header)) {
                throw failure("Unexpected header in " + path.getFileName() + ".", null);
            }
            int fieldCount = header.split("\\|").length;
            List<T> rows = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (int line = 1; line < lines.size(); line++) {
                if (lines.get(line).isBlank()) {
                    continue;
                }
                try {
                    // -1 keeps empty fields at the end of the line.
                    String[] cells = lines.get(line).split("\\|", -1);
                    if (cells.length != fieldCount) {
                        throw new IllegalArgumentException("Wrong number of fields");
                    }
                    T entry = parse.apply(cells);
                    if (!entry.id().matches(prefix + "[0-9]{3,}") || !ids.add(entry.id())) {
                        throw new IllegalArgumentException("Invalid or duplicate ID");
                    }
                    rows.add(entry);
                } catch (RuntimeException invalid) {
                    throw failure("Invalid record in " + path.getFileName() + " at line " + (line + 1) + ".", invalid);
                }
            }
            return rows;
        }

        T find(String id) {
            return all().stream().filter(row -> row.id().equals(id)).findFirst().orElse(null);
        }

        T insert(Function<String, T> create) {
            List<T> rows = all();
            int last = rows.stream().mapToInt(row -> Integer.parseInt(row.id().substring(prefix.length())))
                    .max().orElse(0);
            T entry = create.apply(String.format(Locale.ROOT, "%s%03d", prefix, Math.addExact(last, 1)));
            rows.add(entry);
            save(rows);
            return entry;
        }

        void update(T entry) {
            List<T> rows = all();
            rows.replaceAll(row -> row.id().equals(entry.id()) ? entry : row);
            save(rows);
        }

        void delete(String id) {
            List<T> rows = all();
            rows.removeIf(row -> row.id().equals(id));
            save(rows);
        }

        private void save(List<T> rows) {
            List<String> lines = new ArrayList<>();
            lines.add(header);
            for (T row : rows) {
                lines.add(String.join("|", fields.apply(row)));
            }
            try {
                Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "academy-", ".tmp");
                try {
                    Files.write(temporary, lines);
                    Files.move(temporary, path, ATOMIC_MOVE, REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            } catch (IOException error) {
                throw failure("Could not save " + path.getFileName() + ".", error);
            }
        }

        private static UncheckedIOException failure(String message, Throwable cause) {
            return new UncheckedIOException(message, new IOException(message, cause));
        }
    }
}
