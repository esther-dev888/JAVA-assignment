import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Class schedule, facility reports and ratings of one signed-in instructor. */
final class InstructorService extends InsFacService {
    record ClassDraft(String title, String discipline, String room, LocalDateTime startsAt,
                      int durationMinutes, int capacity, BigDecimal fee) {
    }

    record ClassView(InsFacDomain.TrainingClass trainingClass, long registrations, String status) {
    }

    record RatingView(InsFacDomain.InstructorRating rating, String studentId, InsFacDomain.TrainingClass trainingClass) {
    }

    InstructorService(Path directory, String instructorId) {
        super(directory, instructorId, "INS");
    }

    List<ClassView> classes() {
        completeFinishedClasses();
        LocalDateTime time = now();
        Map<String, Long> registrations = data.bookings.all().stream().filter(InstructorService::active)
                .collect(Collectors.groupingBy(InsFacDomain.Booking::classId, Collectors.counting()));
        return data.classes.all().stream().filter(c -> c.instructorId().equals(userId))
                .sorted(Comparator.comparing(InsFacDomain.TrainingClass::startsAt))
                .map(c -> new ClassView(c, registrations.getOrDefault(c.id(), 0L), classStatus(c, time)))
                .toList();
    }

    /** Saves COMPLETED for this instructor's scheduled classes that have already ended. */
    private void completeFinishedClasses() {
        if (data.classes.all().stream().anyMatch(this::finished)) {
            data.transaction(() -> data.classes.all().stream().filter(this::finished)
                    .forEach(c -> data.classes.update(c.withStatus(InsFacDomain.ClassStatus.COMPLETED))));
        }
    }

    private boolean finished(InsFacDomain.TrainingClass c) {
        return c.instructorId().equals(userId) && c.status() == InsFacDomain.ClassStatus.SCHEDULED
                && !c.endsAt().isAfter(now());
    }

    InsFacDomain.TrainingClass createClass(ClassDraft draft) {
        InsFacDomain.TrainingClass[] created = new InsFacDomain.TrainingClass[1];
        data.transaction(() -> {
            ClassDraft checked = validateSchedule(draft);
            validateScheduleConflicts(null, checked);
            created[0] = data.classes.insert(id -> scheduledClass(id, checked));
        });
        return created[0];
    }

    void editClass(String id, ClassDraft draft) {
        data.transaction(() -> {
            InsFacDomain.TrainingClass previous = ownedClass(id);
            require(upcoming(previous), "Only an upcoming class can be edited.");
            ClassDraft checked = validateSchedule(draft);
            validateScheduleConflicts(id, checked);

            List<InsFacDomain.Booking> registrations = data.bookings.all().stream()
                    .filter(b -> active(b) && b.classId().equals(id)).toList();
            require(checked.capacity() >= registrations.size(),
                    "Capacity cannot be lower than the number of existing registrations.");
            if (!registrations.isEmpty()) {
                require(previous.discipline().equalsIgnoreCase(checked.discipline())
                                && previous.fee().compareTo(checked.fee()) == 0,
                        "Discipline and fee must stay the same for enrolled students.");
            }
            validateStudentConflicts(id, registrations, checked);
            data.classes.update(scheduledClass(id, checked));
        });
    }

    void cancelClass(String id) {
        data.transaction(() -> {
            InsFacDomain.TrainingClass c = ownedClass(id);
            require(upcoming(c), "Only an upcoming class can be cancelled.");
            data.classes.update(c.withStatus(InsFacDomain.ClassStatus.CANCELLED));
        });
    }

    List<InsFacDomain.FacilityIssue> facilityIssues() {
        return data.issues.all().stream().filter(i -> i.instructorId().equals(userId))
                .sorted(Comparator.comparing(InsFacDomain.FacilityIssue::updatedAt).reversed()).toList();
    }

    InsFacDomain.FacilityIssue reportIssue(String title, String location, String description) {
        InsFacDomain.FacilityIssue[] reported = new InsFacDomain.FacilityIssue[1];
        data.transaction(() -> {
            LocalDateTime time = now();
            reported[0] = data.issues.insert(id -> new InsFacDomain.FacilityIssue(id, userId, "",
                    requiredText(title, "Issue title", 100), requiredText(description, "Description", 1000),
                    requiredText(location, "Location", 100), time, InsFacDomain.IssueStatus.OPEN, "", time));
        });
        return reported[0];
    }

    void editIssue(String id, String title, String location, String description) {
        data.transaction(() -> {
            InsFacDomain.FacilityIssue issue = ownedIssue(id);
            data.issues.update(new InsFacDomain.FacilityIssue(id, issue.instructorId(), issue.officerId(),
                    requiredText(title, "Issue title", 100), requiredText(description, "Description", 1000),
                    requiredText(location, "Location", 100), issue.reportedAt(), issue.status(),
                    issue.resolutionNotes(), now()));
        });
    }

    void deleteIssue(String id) {
        data.transaction(() -> {
            ownedIssue(id);
            data.issues.delete(id);
        });
    }

    /** A rating stores only its booking, so the class and instructor are found through the booking. */
    List<RatingView> ratings() {
        Map<String, InsFacDomain.Booking> bookings = byId(data.bookings.all());
        Map<String, InsFacDomain.TrainingClass> classes = byId(data.classes.all());
        List<RatingView> rows = new ArrayList<>();
        for (InsFacDomain.InstructorRating rating : data.ratings.all()) {
            InsFacDomain.Booking booking = bookings.get(rating.bookingId());
            InsFacDomain.TrainingClass c = booking == null ? null : classes.get(booking.classId());
            require(c != null, "The booking or class of rating " + rating.id() + " is missing.");
            if (c.instructorId().equals(userId)) {
                rows.add(new RatingView(rating, booking.studentId(), c));
            }
        }
        rows.sort(Comparator.comparing((RatingView row) -> row.rating().submittedAt()).reversed());
        return rows;
    }

    /** Extra feature: live KPI summary for the Instructor Teaching Overview dashboard. */
    record TeachingSummary(int upcomingClasses, int completedClasses, int cancelledClasses,
                           long activeRegistrations, int totalCapacity, BigDecimal estimatedRevenue,
                           int openIssues, int totalRatings, double averageRating, int[] starCounts) {
    }

    TeachingSummary teachingSummary() {
        List<ClassView> allClasses = classes();
        int upcoming = 0;
        int completed = 0;
        int cancelled = 0;
        long registrations = 0;
        int capacity = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        for (ClassView row : allClasses) {
            InsFacDomain.TrainingClass c = row.trainingClass();
            switch (c.status()) {
                case CANCELLED -> cancelled++;
                case COMPLETED -> {
                    completed++;
                    registrations += row.registrations();
                    capacity += c.capacity();
                    revenue = revenue.add(c.fee().multiply(BigDecimal.valueOf(row.registrations())));
                }
                case SCHEDULED -> {
                    upcoming++;
                    registrations += row.registrations();
                    capacity += c.capacity();
                    revenue = revenue.add(c.fee().multiply(BigDecimal.valueOf(row.registrations())));
                }
            }
        }
        int openIssues = (int) facilityIssues().stream()
                .filter(i -> i.status() != InsFacDomain.IssueStatus.RESOLVED).count();
        List<RatingView> allRatings = ratings();
        int[] stars = new int[5];
        long scoreSum = 0;
        for (RatingView rv : allRatings) {
            int s = rv.rating().score();
            if (s >= 1 && s <= 5) {
                stars[s - 1]++;
                scoreSum += s;
            }
        }
        double avg = allRatings.isEmpty() ? 0.0 : (double) scoreSum / allRatings.size();
        return new TeachingSummary(upcoming, completed, cancelled, registrations, capacity,
                revenue, openIssues, allRatings.size(), avg, stars);
    }

    private InsFacDomain.TrainingClass ownedClass(String id) {
        InsFacDomain.TrainingClass c = data.classes.find(id);
        require(c != null, "This class could not be found.");
        require(c.instructorId().equals(userId), "You can only change your own classes.");
        return c;
    }

    private InsFacDomain.FacilityIssue ownedIssue(String id) {
        InsFacDomain.FacilityIssue issue = facilityIssue(id);
        require(issue.instructorId().equals(userId), "You can only change your own facility reports.");
        return issue;
    }

    private ClassDraft validateSchedule(ClassDraft draft) {
        require(draft.startsAt().isAfter(now()) && draft.startsAt().getYear() <= 2100,
                "Start date and time must be in the future, through 2100.");
        require(draft.durationMinutes() >= 5 && draft.durationMinutes() <= 480,
                "Duration must be from 5 to 480 minutes.");
        // classes.txt stores one date with a start and an end time.
        require(end(draft).toLocalDate().equals(draft.startsAt().toLocalDate()),
                "The class must end before midnight on the same day.");
        require(draft.capacity() >= 1 && draft.capacity() <= 1000, "Capacity must be from 1 to 1,000.");
        require(draft.fee().signum() > 0 && draft.fee().compareTo(new BigDecimal("100000.00")) <= 0
                        && draft.fee().stripTrailingZeros().scale() <= 2,
                "Fee must be from RM 0.01 to RM 100,000.00 with up to two decimal places.");
        return new ClassDraft(requiredText(draft.title(), "Class name", 100),
                requiredText(draft.discipline(), "Discipline", 60),
                requiredText(draft.room(), "Location", 100), draft.startsAt(), draft.durationMinutes(),
                draft.capacity(), draft.fee().setScale(2));
    }

    private void validateScheduleConflicts(String editingId, ClassDraft draft) {
        for (InsFacDomain.TrainingClass other : data.classes.all()) {
            if (other.id().equals(editingId) || other.cancelled() || !overlaps(draft, other)) {
                continue;
            }
            require(!other.instructorId().equals(userId), "You already teach a class at that time.");
            require(!other.room().equalsIgnoreCase(draft.room()), "That location is already booked at that time.");
        }
    }

    private void validateStudentConflicts(String id, List<InsFacDomain.Booking> registrations, ClassDraft draft) {
        Map<String, InsFacDomain.TrainingClass> classes = byId(data.classes.all());
        for (InsFacDomain.Booking other : data.bookings.all()) {
            InsFacDomain.TrainingClass c = classes.get(other.classId());
            boolean clash = active(other) && !other.classId().equals(id) && c != null && !c.cancelled()
                    && overlaps(draft, c);
            require(!clash || registrations.stream().noneMatch(b -> b.studentId().equals(other.studentId())),
                    "The new time overlaps a class booked by " + other.studentId() + ".");
        }
    }

    private InsFacDomain.TrainingClass scheduledClass(String id, ClassDraft draft) {
        return new InsFacDomain.TrainingClass(id, userId, draft.title(), draft.discipline(),
                draft.startsAt().toLocalDate(), draft.startsAt().toLocalTime(), end(draft).toLocalTime(),
                draft.room(), draft.capacity(), draft.fee(), InsFacDomain.ClassStatus.SCHEDULED);
    }

    private boolean upcoming(InsFacDomain.TrainingClass c) {
        return c.status() == InsFacDomain.ClassStatus.SCHEDULED && c.startsAt().isAfter(now());
    }

    private static boolean active(InsFacDomain.Booking booking) {
        return booking.status() == InsFacDomain.BookingStatus.BOOKED;
    }

    private static LocalDateTime end(ClassDraft draft) {
        return draft.startsAt().plusMinutes(draft.durationMinutes());
    }

    private static boolean overlaps(ClassDraft draft, InsFacDomain.TrainingClass other) {
        return draft.startsAt().isBefore(other.endsAt()) && other.startsAt().isBefore(end(draft));
    }

    private static String classStatus(InsFacDomain.TrainingClass c, LocalDateTime time) {
        return switch (c.status()) {
            case CANCELLED -> "Class cancelled";
            case COMPLETED -> "Completed";
            case SCHEDULED -> c.startsAt().isAfter(time) ? "Upcoming" : "In progress";
        };
    }

    private static <T extends InsFacDomain.Entry> Map<String, T> byId(List<T> rows) {
        return rows.stream().collect(Collectors.toMap(InsFacDomain.Entry::id, Function.identity()));
    }
}
