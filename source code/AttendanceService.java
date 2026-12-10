import java.io.IOException;
import java.nio.file.Path;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class AttendanceService {
    enum Status { PRESENT, ABSENT, LATE }
    record Course(String id,String name,String instructor,String discipline,LocalDate date,
                  LocalTime start, LocalTime end,String status) {
        public String toString() { return id+"  "+name+"  |  "+date+"  "+start+"  |  "+status; }
    }
    record Entry(String booking,String student,Course course,String[] mark) {
        String status() { return mark==null ? "UNMARKED" : mark[3]; }
    }
    record Snapshot(List<Course> courses,List<Entry> roster,List<Entry> records) {}
    /** A finished class that still has students without attendance. */
    record Pending(Course course,int unmarked) {}
    private final AttendanceStore store;
    private final String officer;
    AttendanceService(Path path,String officer) {
        if (officer==null || !officer.matches("ATT[0-9]{3,}")) throw new IllegalArgumentException("Expected an attendance officer ID.");
        this.store=new AttendanceStore(path);
        this.officer=officer;
    }
    Snapshot load() throws IOException {
        var courses=new LinkedHashMap<String,Course>();
        for (var row:store.read(AttendanceStore.FileType.CLASSES)) {
            var c=new Course(row[0],row[2],row[1],row[3],LocalDate.parse(row[4]),LocalTime.parse(row[5]),LocalTime.parse(row[6]),row[10]);
            courses.put(c.id(),c);
        }
        var marks=new HashMap<String,String[]>();
        for (var row:store.read(AttendanceStore.FileType.ATTENDANCE)) {
            Status.valueOf(row[3]);
            if (marks.put(row[1],row)!=null) throw new IOException("Duplicate attendance for "+row[1]);
        }
        var roster=new ArrayList<Entry>();
        var records=new ArrayList<Entry>();
        for (var b:store.read(AttendanceStore.FileType.BOOKINGS)) {
            var course=courses.get(b[2]);
            if(course==null) throw new IOException("Missing class for "+b[0]);
            var e=new Entry(b[0],b[1],course,marks.remove(b[0]));
            if (b[4].equals("BOOKED")) roster.add(e);
            if (e.mark()!=null) records.add(e);
        }
        if (!marks.isEmpty()) throw new IOException("Missing booking for attendance: "+marks.keySet());
        return new Snapshot(List.copyOf(courses.values()),roster,records);
    }
    /** Attendance opens after the class ends, and never for a cancelled class. */
    private static boolean canMark(Course c) {
        return !c.status().equals("CANCELLED") && !LocalDateTime.now().isBefore(c.date().atTime(c.end()));
    }
    /** Lists finished classes with unmarked students, oldest first. The roster holds active bookings only. */
    static List<Pending> pending(List<Entry> roster) {
        var unmarked=new HashMap<Course,Integer>();
        for(var e:roster)
            if(e.mark()==null && canMark(e.course())) unmarked.merge(e.course(),1,Integer::sum);
        var result=new ArrayList<Pending>();
        unmarked.forEach((course,count)->result.add(new Pending(course,count)));
        result.sort(Comparator.comparing((Pending p)->p.course().date()).thenComparing(p->p.course().start())
            .thenComparing(p->p.course().id()));
        return result;
    }
    void record(Entry displayed,Status status) throws IOException {
        Objects.requireNonNull(status);
        store.transaction(()->{
            var entry=load().roster().stream().filter(e->e.booking().equals(displayed.booking())).findFirst()
                .orElseThrow(()->new IOException("Booking is no longer active."));
            if (!entry.course().equals(displayed.course()) || !Arrays.equals(entry.mark(),displayed.mark()))
                throw new IOException("This record changed. Refresh the roster before recording.");
            var c=entry.course();
            if (!canMark(c))
                throw new IOException("Attendance opens after class ends. Cancelled classes cannot be marked.");
            var rows=store.read(AttendanceStore.FileType.ATTENDANCE);
            String now=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            if (entry.mark()==null) {
                int max=0;
                for (var r:rows) {
                    if (!r[0].matches("ATD[0-9]{3,}")) throw new IOException("Invalid attendance ID: "+r[0]);
                    max=Math.max(max,Integer.parseInt(r[0].substring(3)));
                }
                String id=String.format(Locale.ROOT,"ATD%03d",Math.addExact(max,1));
                rows.add(new String[]{id,entry.booking(),officer,status.name(),now,now});
            } else {
                var row=rows.stream().filter(r->r[1].equals(entry.booking())).findFirst().orElseThrow();
                row[2]=officer;
                row[3]=status.name();
                row[5]=now;
            }
            store.save(AttendanceStore.FileType.ATTENDANCE,rows);
        });
    }
    static Map<String,int[]> report(List<Entry> records, boolean byStudent) {
        var totals=new TreeMap<String,int[]>();
        for(var e:records) {
            String group=byStudent ? e.student() : e.course().id()+"  "+e.course().name();
            int[] counts=totals.computeIfAbsent(group,k->new int[Status.values().length]);
            counts[Status.valueOf(e.status()).ordinal()]++;
        }
        return totals;
    }
}
