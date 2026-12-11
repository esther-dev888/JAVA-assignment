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

        // Extra feature: stock alert filter
        JComboBox<String> stockFilter = new JComboBox<>(
                new String[]{"All stock", "Out of stock", "Low stock (<= 5)", "In stock"});
        Forms.disableHtml(stockFilter);
        stockFilter.addActionListener(e -> applyStockFilter(table, Forms.selected(stockFilter)));
        table.toolbar().add(Theme.label("Stock alert", 13, Font.PLAIN, Theme.MUTED));
        table.toolbar().add(stockFilter);

        action(table, "Add equipment", true, () -> editEquipment(null));
        selectionAction(table, "Adjust stock (+/-)", false, this::adjustStock);
        selectionAction(table, "Edit", false, this::editEquipment);
        selectionAction(table, "Delete", false, equipment -> {
            if (Forms.confirm(this, "Delete equipment", "Delete equipment record " + equipment.id() + "?")) {
                mutate(() -> service.deleteEquipment(equipment.id()));
            }
        });
        addPage("Equipment inventory", table, () -> table.setRows(service.equipment()));
    }

    /** Extra feature: quick restock (+N) or deduction (-N) dialog. */
    private void adjustStock(InsFacDomain.Equipment item) {
        Forms fields = new Forms();
        fields.field("Equipment", Theme.label(item.id() + " · " + item.name(), 14, Font.BOLD, Theme.TEXT));
        fields.field("Current stock", Theme.label(
                item.quantity() + " units (" + FacilitiesService.stockStatus(item) + ")", 14, Font.PLAIN, Theme.MUTED));
        JTextField delta = fields.line("Adjustment (+/-)", "+5");
        fields.field("", Theme.label("Enter a positive number to restock or a negative number to deduct.",
                12, Font.PLAIN, Theme.MUTED));
        form(fields, "Quick stock adjust · " + item.id(), "Apply", () -> {
            int change = Forms.integer(delta, "Adjustment");
            service.adjustStock(item.id(), change);
        });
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

        // Extra feature: filter stock report by alert level
        JComboBox<String> stockFilter = new JComboBox<>(
                new String[]{"All stock", "Out of stock", "Low stock (<= 5)", "In stock"});
        Forms.disableHtml(stockFilter);
        stockFilter.addActionListener(e -> applyStockFilter(table, Forms.selected(stockFilter)));
        table.toolbar().add(Theme.label("Stock alert", 13, Font.PLAIN, Theme.MUTED));
        table.toolbar().add(stockFilter);

        JLabel totals = Theme.label("", 13, Font.BOLD, Theme.TEXT);
        table.actions().add(totals);
        table.onVisibleRowsChanged(rows -> {
            long units = rows.stream().mapToLong(InsFacDomain.Equipment::quantity).sum();
            long lowStock = rows.stream()
                    .filter(e -> e.quantity() > 0 && e.quantity() <= FacilitiesService.LOW_STOCK_THRESHOLD).count();
            long outOfStock = rows.stream().filter(e -> e.quantity() == 0).count();
            String unitLabel = units == 1 ? " unit" : " units";
            totals.setText(units + unitLabel
                    + "    ·    " + lowStock + " low-stock"
                    + "    ·    " + outOfStock + " out-of-stock");
        });
        addPage("Inventory stock report", table, () -> table.setRows(service.equipment()));
    }

    private static void applyStockFilter(TableView<InsFacDomain.Equipment> table, String selected) {
        table.setFilter(item -> {
            if (selected == null || "All stock".equals(selected)) {
                return true;
            }
            if ("Out of stock".equals(selected)) {
                return item.quantity() == 0;
            }
            if ("Low stock (<= 5)".equals(selected)) {
                return item.quantity() > 0 && item.quantity() <= FacilitiesService.LOW_STOCK_THRESHOLD;
            }
            return item.quantity() > FacilitiesService.LOW_STOCK_THRESHOLD;
        });
    }

    private static List<TableView.Column<InsFacDomain.Equipment>> equipmentColumns() {
        return List.of(TableView.text("Equipment ID", 105, InsFacDomain.Equipment::id),
                TableView.text("Equipment name", 175, InsFacDomain.Equipment::name),
                TableView.text("Category", 115, InsFacDomain.Equipment::category),
                TableView.number("Quantity", 80, Integer.class, InsFacDomain.Equipment::quantity),
                TableView.text("Stock status", 100, FacilitiesService::stockStatus),
                TableView.text("Description", 210, InsFacDomain.Equipment::description),
                TableView.text("Updated", 140, e -> InsFacDomain.Formats.dateTime(e.updatedAt())));
    }
}
