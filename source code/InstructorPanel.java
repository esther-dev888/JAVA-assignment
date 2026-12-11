import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/** Embed this panel after the shared login has authenticated an Instructor. */
@SuppressWarnings("serial")
public final class InstructorPanel extends InsFacWorkspace {
    private final InstructorService service;

    public InstructorPanel(Path dataDirectory, String authenticatedInstructorId) {
        service = new InstructorService(dataDirectory, authenticatedInstructorId);
        schedule();
        facilities();
        ratings();
        teachingOverview();
        start();
    }

    /** Extra feature: live Teaching Overview KPI dashboard with rating breakdown bars. */
    private void teachingOverview() {
        JPanel root = Theme.panel(new BorderLayout(0, 16));
        JPanel cards = Theme.panel(new GridLayout(2, 2, 14, 14));

        JLabel classesVal = Theme.label("0", 24, Font.BOLD, Theme.TEAL);
        JLabel classesSub = Theme.label("", 13, Font.PLAIN, Theme.MUTED);
        cards.add(metricCard("Teaching Schedule", classesVal, classesSub));

        JLabel enrollVal = Theme.label("0", 24, Font.BOLD, Theme.NAVY);
        JLabel enrollSub = Theme.label("", 13, Font.PLAIN, Theme.MUTED);
        cards.add(metricCard("Enrollments & Est. Revenue", enrollVal, enrollSub));

        JLabel ratingVal = Theme.label("—", 24, Font.BOLD, Theme.TEAL);
        JLabel ratingSub = Theme.label("", 13, Font.PLAIN, Theme.MUTED);
        cards.add(metricCard("Average Student Rating", ratingVal, ratingSub));

        JLabel issueVal = Theme.label("0", 24, Font.BOLD, Theme.NAVY);
        JLabel issueSub = Theme.label("", 13, Font.PLAIN, Theme.MUTED);
        cards.add(metricCard("Open Facility Reports", issueVal, issueSub));

        JPanel breakdownCard = new JPanel(new BorderLayout(0, 10));
        breakdownCard.setBackground(Theme.SURFACE);
        breakdownCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE), Theme.padding(16, 18, 16, 18)));
        breakdownCard.add(Theme.label("Student Rating Distribution (5★ to 1★)", 14, Font.BOLD, Theme.TEXT),
                BorderLayout.NORTH);

        JPanel barGrid = Theme.panel(new GridLayout(5, 1, 0, 8));
        JProgressBar[] bars = new JProgressBar[5];
        JLabel[] counts = new JLabel[5];
        for (int star = 5; star >= 1; star--) {
            int idx = star - 1;
            JPanel row = Theme.panel(new BorderLayout(12, 0));
            row.add(Theme.label(star + " stars", 13, Font.BOLD, Theme.MUTED), BorderLayout.WEST);
            JProgressBar bar = new JProgressBar(0, 100);
            bar.setStringPainted(true);
            bar.setForeground(Theme.TEAL);
            bars[idx] = bar;
            row.add(bar, BorderLayout.CENTER);
            JLabel countLabel = Theme.label("0", 13, Font.PLAIN, Theme.TEXT);
            counts[idx] = countLabel;
            row.add(countLabel, BorderLayout.EAST);
            barGrid.add(row);
        }
        breakdownCard.add(barGrid, BorderLayout.CENTER);

        root.add(cards, BorderLayout.NORTH);
        root.add(breakdownCard, BorderLayout.CENTER);

        addPage("Teaching overview",
                "Real-time summary of your classes, enrollments, estimated revenue, facility reports, and ratings.",
                root, () -> {
                    InstructorService.TeachingSummary s = service.teachingSummary();
                    classesVal.setText(s.upcomingClasses() + " upcoming");
                    classesSub.setText(s.completedClasses() + " completed  ·  " + s.cancelledClasses() + " cancelled");
                    double occ = s.totalCapacity() == 0 ? 0.0 : (s.activeRegistrations() * 100.0) / s.totalCapacity();
                    enrollVal.setText(s.activeRegistrations() + " students");
                    enrollSub.setText(String.format(Locale.ROOT, "Est. revenue: %s  ·  Occupancy: %.1f%%",
                            InsFacDomain.Formats.money(s.estimatedRevenue()), occ));
                    ratingVal.setText(s.totalRatings() == 0
                            ? "No ratings yet"
                            : String.format(Locale.ROOT, "%.2f / 5.00", s.averageRating()));
                    ratingSub.setText("From " + s.totalRatings()
                            + (s.totalRatings() == 1 ? " student review" : " student reviews"));
                    issueVal.setText(Integer.toString(s.openIssues()));
                    issueSub.setText(s.openIssues() == 0
                            ? "All reported facility issues are resolved"
                            : "Open or in-progress with Facilities Officer");

                    for (int idx = 0; idx < 5; idx++) {
                        int count = s.starCounts()[idx];
                        int pct = s.totalRatings() == 0 ? 0 : (int) Math.round((count * 100.0) / s.totalRatings());
                        bars[idx].setValue(pct);
                        bars[idx].setString(pct + "%");
                        counts[idx].setText(count + (count == 1 ? " review" : " reviews"));
                    }
                });
    }

    private static JPanel metricCard(String title, JLabel value, JLabel subtitle) {
        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBackground(Theme.SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE), Theme.padding(16, 18, 16, 18)));
        card.add(Theme.label(title, 13, Font.BOLD, Theme.MUTED), BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        card.add(subtitle, BorderLayout.SOUTH);
        return card;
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
