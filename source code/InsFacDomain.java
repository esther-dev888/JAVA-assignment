import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

/** Records used by the Instructor and Facilities Officer roles, in text-file column order. */
final class InsFacDomain {
    private InsFacDomain() {
    }

    interface Entry {
        String id();
    }

    enum ClassStatus {
        SCHEDULED, COMPLETED, CANCELLED
    }

    enum BookingStatus {
        BOOKED, CANCELLED
    }

    enum IssueStatus {
        OPEN("Open"),
        IN_PROGRESS("In progress"),
        RESOLVED("Resolved");

        private final String label;

        IssueStatus(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    record TrainingClass(String id, String instructorId, String title, String discipline,
                         LocalDate date, LocalTime startTime, LocalTime endTime, String room,
                         int capacity, BigDecimal fee, ClassStatus status) implements Entry {
        LocalDateTime startsAt() {
            return date.atTime(startTime);
        }

        LocalDateTime endsAt() {
            return date.atTime(endTime);
        }

        int durationMinutes() {
            return (int) java.time.Duration.between(startTime, endTime).toMinutes();
        }

        boolean cancelled() {
            return status == ClassStatus.CANCELLED;
        }

        TrainingClass withStatus(ClassStatus newStatus) {
            return new TrainingClass(id, instructorId, title, discipline, date, startTime, endTime,
                    room, capacity, fee, newStatus);
        }
    }

    record Booking(String id, String studentId, String classId, LocalDateTime createdAt,
                   BookingStatus status) implements Entry {
    }

    record InstructorRating(String id, String bookingId, int score, String comment,
                            LocalDateTime submittedAt) implements Entry {
    }

    record FacilityIssue(String id, String instructorId, String officerId, String title,
                         String description, String location, LocalDateTime reportedAt,
                         IssueStatus status, String resolutionNotes,
                         LocalDateTime updatedAt) implements Entry {
    }

    record Equipment(String id, String name, String category, int quantity, String description,
                     LocalDateTime updatedAt) implements Entry {
    }

    /** Date, time and money formats, shared by the screens and the text files. */
    static final class Formats {
        static final DateTimeFormatter DATE_TIME = pattern("uuuu-MM-dd HH:mm");
        private static final DateTimeFormatter DATE = pattern("uuuu-MM-dd");
        private static final DateTimeFormatter TIME = pattern("HH:mm");
        private static final DateTimeFormatter STORED_DATE_TIME = pattern("uuuu-MM-dd HH:mm:ss");

        private Formats() {
        }

        private static DateTimeFormatter pattern(String pattern) {
            return DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
        }

        static String dateTime(LocalDateTime value) {
            return DATE_TIME.format(value);
        }

        static String money(BigDecimal value) {
            return String.format(Locale.ROOT, "RM %,.2f", value);
        }

        static String storedDate(LocalDate value) {
            return DATE.format(value);
        }

        static LocalDate parseDate(String value) {
            return LocalDate.parse(value, DATE);
        }

        static String storedTime(LocalTime value) {
            return TIME.format(value);
        }

        static LocalTime parseTime(String value) {
            return LocalTime.parse(value, TIME);
        }

        static String storedDateTime(LocalDateTime value) {
            return STORED_DATE_TIME.format(value);
        }

        static LocalDateTime parseDateTime(String value) {
            return LocalDateTime.parse(value, STORED_DATE_TIME);
        }
    }

    static final class ValidationException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ValidationException(String message) {
            super(message);
        }
    }
}
