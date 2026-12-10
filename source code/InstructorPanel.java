import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

/** Embed this panel after the shared login has authenticated an Instructor. */
@SuppressWarnings("serial")
public final class InstructorPanel extends InsFacWorkspace {
    private final InstructorService service;

    public InstructorPanel(Path dataDirectory, String authenticatedInstructorId) {
        service = new InstructorService(dataDirectory, authenticatedInstructorId);
        schedule();
        facilities();
        ratings();
        start();
    }

    private void schedule() {
        TableView<InstructorService.ClassView> table = new TableView<>("Search classes", List.of(
                TableView.text("Class ID", 75, row -> row.trainingClass().id()),
                TableView.text("Class", 150, row -> row.trainingClass().title()),
                TableView.text("Discipline", 85, row -> row.trainingClass().discipline()),
                TableView.text("Starts", 125, row -> InsFacDomain.Formats.dateTime(row.trainingClass().startsAt())),
                TableView.text("Ends", 60, row -> InsFacDomain.Formats.storedTime(row.trainingClass().endTime())),
                TableView.text("Location", 80, row -> row.trainingClass().room()),
                TableView.number("Fee", 80, BigDecimal.class, row -> row.trainingClass().fee()),
                TableView.text("Registered", 83, row -> row.registrations() + " / " + row.trainingClass().capacity()),
                TableView.text("Status", 115, InstructorService.ClassView::status)));
        action(table, "Add class", true, () -> editClass(null));
        selectionAction(table, "View details", false, this::showClass);
        selectionAction(table, "Edit", false, row -> editClass(row.trainingClass()));
        selectionAction(table, "Cancel class", false, row -> {
            String id = row.trainingClass().id();
            if (Forms.confirm(this, "Cancel class",
                    "Cancel " + id + "? Its bookings will show that the class was cancelled.")) {
                mutate(() -> service.cancelClass(id));
            }
        });
        addPage("Class schedule", table, () -> table.setRows(service.classes()));
    }

    private void showClass(InstructorService.ClassView row) {
        InsFacDomain.TrainingClass c = row.trainingClass();
        Forms.message(this, c.id() + " · " + c.title(), """
                Discipline: %s
                Location: %s
                Starts: %s
                Ends: %s
                Registration: %d / %d
                Fee: %s
                Status: %s
                """.formatted(c.discipline(), c.room(), InsFacDomain.Formats.dateTime(c.startsAt()),
                InsFacDomain.Formats.dateTime(c.endsAt()), row.registrations(), c.capacity(),
                InsFacDomain.Formats.money(c.fee()), row.status()));
    }

    private void editClass(InsFacDomain.TrainingClass existing) {
        Forms fields = new Forms();
        boolean adding = existing == null;
        JTextField title = fields.line("Class name", adding ? "" : existing.title());
        JTextField discipline = fields.line("Discipline", adding ? "" : existing.discipline());
        JTextField room = fields.line("Location", adding ? "" : existing.room());
        JTextField start = fields.line("Start (YYYY-MM-DD HH:mm)", InsFacDomain.Formats.dateTime(adding
                ? service.now().toLocalDate().plusDays(1).atTime(12, 0) : existing.startsAt()));
        JTextField duration = fields.line("Duration (minutes)", adding ? "60"
                : Integer.toString(existing.durationMinutes()));
        JTextField capacity = fields.line("Capacity", adding ? "10" : Integer.toString(existing.capacity()));
        JTextField fee = fields.line("Fee (RM)", adding ? "30.00" : existing.fee().toPlainString());

        form(fields, adding ? "Add class" : "Edit " + existing.id(), "Save", () -> {
            InstructorService.ClassDraft draft = new InstructorService.ClassDraft(title.getText(),
                    discipline.getText(), room.getText(), Forms.startTime(start),
                    Forms.integer(duration, "Duration"), Forms.integer(capacity, "Capacity"), Forms.fee(fee));
            if (adding) {
                service.createClass(draft);
            } else {
                service.editClass(existing.id(), draft);
            }
        });
    }

    private void facilities() {
        TableView<InsFacDomain.FacilityIssue> table = issues(false);
        action(table, "Report problem", true, () -> editIssue(null));
        selectionAction(table, "View details", false, issue -> showIssue(this, issue));
        selectionAction(table, "Edit", false, this::editIssue);
        selectionAction(table, "Delete", false, issue -> {
            if (Forms.confirm(this, "Delete report", "Delete facility report " + issue.id() + "?")) {
                mutate(() -> service.deleteIssue(issue.id()));
            }
        });
        addPage("Facility problems", table, () -> table.setRows(service.facilityIssues()));
    }

    private void editIssue(InsFacDomain.FacilityIssue existing) {
        Forms fields = new Forms();
        boolean adding = existing == null;
        JTextField title = fields.line("Issue title", adding ? "" : existing.title());
        JTextField location = fields.line("Location", adding ? "" : existing.location());
        JTextArea description = fields.note("Description", adding ? "" : existing.description());
        form(fields, adding ? "Report facility problem" : "Edit " + existing.id(), "Save", () -> {
            if (adding) {
                service.reportIssue(title.getText(), location.getText(), description.getText());
            } else {
                service.editIssue(existing.id(), title.getText(), location.getText(), description.getText());
            }
        });
    }

    private void ratings() {
        TableView<InstructorService.RatingView> table = new TableView<>("Search ratings", List.of(
                TableView.text("Rating ID", 91, row -> row.rating().id()),
                TableView.text("Class", 155, row -> row.trainingClass().title()),
                TableView.text("Student ID", 100, InstructorService.RatingView::studentId),
                TableView.number("Score / 5", 77, Integer.class, row -> row.rating().score()),
                TableView.text("Comment", 208, row -> row.rating().comment()),
                TableView.text("Submitted", 145, row -> InsFacDomain.Formats.dateTime(row.rating().submittedAt()))));
        selectionAction(table, "View details", true, this::showRating);
        addPage("Instructor ratings", table, () -> table.setRows(service.ratings()));
    }

    private void showRating(InstructorService.RatingView row) {
        InsFacDomain.InstructorRating r = row.rating();
        Forms.message(this, "Instructor rating " + r.id(), """
                Class: %s (%s)
                Student ID: %s
                Submitted: %s
                Score: %d / 5

                Comment
                %s
                """.formatted(row.trainingClass().title(), row.trainingClass().id(), row.studentId(),
                InsFacDomain.Formats.dateTime(r.submittedAt()), r.score(), orDash(r.comment())));
    }
}
