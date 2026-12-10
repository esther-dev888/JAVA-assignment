import java.io.IOException;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.*;

final class StudentService {
    /** Attendance summary of one student. Unmarked classes are not included. */
    record Progress(int present,int late,int absent,List<String[]> disciplines) {
        int attended() { return present+late; }
        int total() { return present+late+absent; }
        double rate() { return total()==0 ? 0 : attended()*100.0/total(); }
        boolean low() { return total()>0 && attended()*100 < total()*MIN_ATTENDANCE; }
    }
    static final int MIN_ATTENDANCE = 80;
    private static final StudentStore.FileType CLASSES = StudentStore.FileType.CLASSES,
        BOOKINGS = StudentStore.FileType.BOOKINGS, PAYMENTS = StudentStore.FileType.PAYMENTS,
        ATTENDANCE = StudentStore.FileType.ATTENDANCE, RATINGS = StudentStore.FileType.RATINGS;
    private final StudentStore store;
    private final String student;
    StudentService(StudentStore store, String student) {
        require(student != null && student.matches("STU[0-9]{3,}"),
            "Expected a student ID.");
        this.store = store;
        this.student = student;
    }
    private static String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
    private static String id(List<String[]> rows, String prefix) {
        int max = 0;
        for (String[] row : rows) {
            require(row[0].matches(prefix+"[0-9]+"), "Invalid record ID: "+row[0]);
            max = Math.max(max, Integer.parseInt(row[0].substring(prefix.length())));
        }
        return String.format(Locale.ROOT,"%s%03d",prefix,Math.addExact(max,1));
    }
    private static String[] find(List<String[]> rows, String key) {
        return rows.stream().filter(r -> r[0].equals(key)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Record unavailable: "+key));
    }
    private static boolean future(String[] course) {
        return course[10].equals("SCHEDULED") && LocalDateTime.of(LocalDate.parse(course[4]),
            LocalTime.parse(course[5])).isAfter(LocalDateTime.now());
    }
    private List<String[]> ownBookings() throws IOException {
        return store.read(BOOKINGS).stream().filter(b -> b[1].equals(student)).toList();
    }
    List<String[]> classes() throws IOException {
        return store.read(CLASSES).stream().filter(StudentService::future).toList();
    }
    List<String[]> bookings() throws IOException {
        var courses = store.read(CLASSES);
        var result = new ArrayList<String[]>();
        for (var b : ownBookings()) {
            var c = find(courses,b[2]);
            result.add(new String[]{b[0],c[0],c[2],c[4],c[5],b[4],c[10],c[9]});
        }
        return result;
    }
    List<String[]> payments() throws IOException { return ownDetails(PAYMENTS); }
    /** Builds the attendance counts and the classes attended per discipline. */
    Progress progress() throws IOException {
        var own = ownBookings();
        var courses = store.read(CLASSES);
        int present = 0, late = 0, absent = 0;
        Map<String,Integer> attended = new TreeMap<>();
        for (var mark : ownDetails(ATTENDANCE)) {
            String discipline = find(courses,find(own,mark[1])[2])[3];
            switch (mark[3]) {
                case "PRESENT" -> present++;
                case "LATE" -> late++;
                case "ABSENT" -> absent++;
                default -> throw new IOException("Invalid attendance status: "+mark[3]);
            }
            attended.merge(discipline,mark[3].equals("ABSENT") ? 0 : 1,Integer::sum);
        }
        var disciplines = new ArrayList<String[]>();
        attended.forEach((name,count)->disciplines.add(new String[]{name,Integer.toString(count)}));
        return new Progress(present,late,absent,disciplines);
    }
    /** Returns the receipt of one PAID payment as label and value pairs. */
    Map<String,String> receipt(String paymentId) throws IOException {
        var payment = find(payments(),paymentId);
        require(payment[5].equals("PAID"),"Only PAID payments have a receipt.");
        var booking = find(ownBookings(),payment[1]);
        var course = find(store.read(CLASSES),booking[2]);
        var lines = new LinkedHashMap<String,String>();
        lines.put("Payment ID",payment[0]);
        lines.put("Date/time",payment[3]);
        lines.put("Payment method",payment[4]);
        lines.put("Status",payment[5]);
        lines.put("Student ID",student);
        lines.put("Booking ID",booking[0]);
        lines.put("Class",course[2]);
        lines.put("Class date",course[4]);
        lines.put("Class time",course[5]+" - "+course[6]);
        lines.put("Instructor ID",course[1]);
        // Use the amount recorded at payment time, not the current class fee.
        lines.put("Total paid (RM)",payment[2]);
        return lines;
    }
    List<String[]> ratings() throws IOException { var own = ownBookings();
        var courses = store.read(CLASSES);
        var result = new ArrayList<String[]>();
        for (var rating : ownDetails(RATINGS)) {
            var course = find(courses,find(own,rating[1])[2]);
            var row = Arrays.copyOf(rating,7);
            row[5] = course[1];
            row[6] = course[2];
            result.add(row);
        }
        return result; }
    List<String[]> instructorRatings() throws IOException {
        Map<String, String> classByBooking = new HashMap<>();
        for (var booking : store.read(BOOKINGS)) {
            classByBooking.put(booking[0], booking[2]);
        }
        Map<String, String> instructorByClass = new HashMap<>();
        for (var course : store.read(CLASSES)) {
            instructorByClass.put(course[0], course[1]);
        }

        Map<String, IntSummaryStatistics> ratingsByInstructor = new TreeMap<>();
        for (var rating : store.read(RATINGS)) {
            String classId = classByBooking.get(rating[1]);
            if (classId == null) {
                throw new IOException("Missing booking for rating " + rating[0] + ": " + rating[1]);
            }
            String instructorId = instructorByClass.get(classId);
            if (instructorId == null) {
                throw new IOException("Missing class for booking " + rating[1] + ": " + classId);
            }
            int score = Integer.parseInt(rating[2]);
            require(score >= 1 && score <= 5, "Invalid score for rating " + rating[0]);
            ratingsByInstructor.computeIfAbsent(instructorId, key -> new IntSummaryStatistics())
                .accept(score);
        }

        var result = new ArrayList<String[]>();
        ratingsByInstructor.forEach((instructorId, stats) -> result.add(new String[]{
            instructorId, Long.toString(stats.getCount()),
            String.format(Locale.ROOT, "%.2f", stats.getAverage())
        }));
        return result;
    }
    private List<String[]> ownDetails(StudentStore.FileType type) throws IOException {
        var keys = ownBookings().stream().map(b->b[0]).collect(Collectors.toSet());
        return store.read(type).stream().filter(r->keys.contains(r[1])).toList();
    }
    private String[] active(List<String[]> rows,String key) {
        var b = find(rows,key);
        require(b[1].equals(student) && b[4].equals("BOOKED"), "Select your active booking.");
        return b;
    }
    private void checkSeat(List<String[]> bookings,String[] course) {
        require(future(course),"Select a future scheduled class.");
        var reserved = bookings.stream().filter(b->b[2].equals(course[0]) && b[4].equals("BOOKED")).toList();
        require(reserved.stream().noneMatch(b->b[1].equals(student)), "Already booked.");
        require(reserved.size() < Integer.parseInt(course[8]), "Class is full.");
    }
    void book(String classId) throws IOException {
        store.transaction(()->{
            var rows = store.read(BOOKINGS);
            checkSeat(rows,find(store.read(CLASSES),classId));
            rows.add(new String[]{id(rows,"BKG"),student,classId,now(),"BOOKED"});
            store.save(BOOKINGS,rows);
        });
    }
    private boolean paid(String booking) throws IOException {
        return store.read(PAYMENTS).stream().anyMatch(p->p[1].equals(booking) && p[5].equals("PAID"));
    }
    void changeBooking(String key,String newClass) throws IOException {
        store.transaction(()->{
            var rows = store.read(BOOKINGS);
            var booking = active(rows,key);
            var courses = store.read(CLASSES);
            require(future(find(courses,booking[2])), "Only future scheduled bookings can be changed.");
            require(!paid(key), "Paid bookings require staff assistance.");
            if (newClass == null) booking[4] = "CANCELLED";
            else {
                checkSeat(rows,find(courses,newClass));
                booking[2] = newClass;
            }
            store.save(BOOKINGS,rows);
        });
    }
    /** Saves a payment and returns its new payment ID. */
    String pay(String key,String method) throws IOException {
        String[] paymentId = new String[1];
        store.transaction(()->{
            require(Set.of("CASH","CARD","BANK_TRANSFER").contains(method),"Choose a payment method.");
            var booking = active(store.read(BOOKINGS),key);
            var course = find(store.read(CLASSES),booking[2]);
            require(!course[10].equals("CANCELLED"),"Class was cancelled.");
            require(!paid(key),"This booking is already paid.");
            var amount = new BigDecimal(course[9]).setScale(2);
            require(amount.signum()>=0,"Invalid fee.");
            var rows = store.read(PAYMENTS);
            paymentId[0] = id(rows,"PAY");
            rows.add(new String[]{paymentId[0],key,amount.toPlainString(),now(),method,"PAID"});
            store.save(PAYMENTS,rows);
        });
        return paymentId[0];
    }
    void rate(String key,int score,String comment) throws IOException {
        store.transaction(()->{
            active(store.read(BOOKINGS),key);
            require(score>=1 && score<=5,"Choose a score from 1 to 5.");
            require(!comment.contains("|") && comment.lines().count()<=1 && !comment.contains("\n") && !comment.contains("\r"),"Use a single-line comment without |.");
            require(store.read(ATTENDANCE).stream().anyMatch(a->a[1].equals(key)
                && Set.of("PRESENT","LATE").contains(a[3])),"A present or late attendance record is required.");
            var rows = store.read(RATINGS);
            require(rows.stream().noneMatch(r->r[1].equals(key)),"Already rated.");
            rows.add(new String[]{id(rows,"RTG"),key,Integer.toString(score),comment.strip(),now()});
            store.save(RATINGS,rows);
        });
    }
}
