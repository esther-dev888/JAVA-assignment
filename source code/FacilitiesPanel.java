import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.Font;
import java.nio.file.Path;
import java.util.List;

/** Embed this panel after the shared login has authenticated a Facilities Officer. */
@SuppressWarnings("serial")
public final class FacilitiesPanel extends InsFacWorkspace {
    private final FacilitiesService service;

    public FacilitiesPanel(Path dataDirectory, String authenticatedOfficerId) {
        service = new FacilitiesService(dataDirectory, authenticatedOfficerId);
        equipmentInventory();
        facilityProblems();
        stockReport();
        start();
    }

    private void equipmentInventory() {
        TableView<InsFacDomain.Equipment> table = new TableView<>("Search equipment", equipmentColumns());
        action(table, "Add equipment", true, () -> editEquipment(null));
        selectionAction(table, "Edit", false, this::editEquipment);
        selectionAction(table, "Delete", false, equipment -> {
            if (Forms.confirm(this, "Delete equipment", "Delete equipment record " + equipment.id() + "?")) {
                mutate(() -> service.deleteEquipment(equipment.id()));
            }
        });
        addPage("Equipment inventory", table, () -> table.setRows(service.equipment()));
    }

    private void editEquipment(InsFacDomain.Equipment existing) {
        Forms fields = new Forms();
        boolean adding = existing == null;
        JTextField name = fields.line("Equipment name", adding ? "" : existing.name());
        JTextField category = fields.line("Category", adding ? "" : existing.category());
        JTextField quantity = fields.line("Quantity", adding ? "0" : Integer.toString(existing.quantity()));
        JTextArea description = fields.note("Description", adding ? "" : existing.description());
        form(fields, adding ? "Add equipment" : "Edit " + existing.id(), "Save", () -> {
            int count = Forms.integer(quantity, "Quantity");
            if (adding) {
                service.addEquipment(name.getText(), category.getText(), count, description.getText());
            } else {
                service.editEquipment(existing.id(), name.getText(), category.getText(), count,
                        description.getText());
            }
        });
    }

    private void facilityProblems() {
        TableView<InsFacDomain.FacilityIssue> table = issues(true);
        selectionAction(table, "View details", false, issue -> showIssue(this, issue));
        selectionAction(table, "Update status", true, this::updateStatus);
        addPage("Facility problems", table, () -> table.setRows(service.facilityIssues()));
    }

    private void updateStatus(InsFacDomain.FacilityIssue issue) {
        Forms fields = new Forms();
        JComboBox<InsFacDomain.IssueStatus> status = fields.options("Status", InsFacDomain.IssueStatus.values(), issue.status());
        JTextArea notes = fields.note("Resolution notes", issue.resolutionNotes());
        JLabel hint = Theme.label("Resolution notes are required when closing a report.", 12, Font.PLAIN, Theme.MUTED);
        fields.field("", hint);
        form(fields, "Update facility report " + issue.id(), "Save",
                () -> service.updateIssueStatus(issue.id(), Forms.selected(status), notes.getText()));
    }

    private void stockReport() {
        TableView<InsFacDomain.Equipment> table = new TableView<>("Equipment ID or name", equipmentColumns());
        table.setSearchColumns(0, 1);
        JLabel totals = Theme.label("", 13, Font.BOLD, Theme.TEXT);
        table.actions().add(totals);
        table.onVisibleRowsChanged(rows -> {
            long units = rows.stream().mapToLong(InsFacDomain.Equipment::quantity).sum();
            long outOfStock = rows.stream().filter(e -> e.quantity() == 0).count();
            String unitLabel = units == 1 ? " unit" : " units";
            String stockLabel = outOfStock == 1 ? " out-of-stock item" : " out-of-stock items";
            totals.setText(units + unitLabel + "    ·    " + outOfStock + stockLabel);
        });
        addPage("Inventory stock report", table, () -> table.setRows(service.equipment()));
    }

    private static List<TableView.Column<InsFacDomain.Equipment>> equipmentColumns() {
        return List.of(TableView.text("Equipment ID", 105, InsFacDomain.Equipment::id),
                TableView.text("Equipment name", 180, InsFacDomain.Equipment::name),
                TableView.text("Category", 120, InsFacDomain.Equipment::category),
                TableView.number("Quantity", 85, Integer.class, InsFacDomain.Equipment::quantity),
                TableView.text("Description", 230, InsFacDomain.Equipment::description),
                TableView.text("Updated", 140, e -> InsFacDomain.Formats.dateTime(e.updatedAt())));
    }
}
