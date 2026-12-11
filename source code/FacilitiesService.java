import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/** Equipment inventory and facility problem updates of one signed-in facilities officer. */
final class FacilitiesService extends InsFacService {
    FacilitiesService(Path directory, String officerId) {
        super(directory, officerId, "FAC");
    }

    List<InsFacDomain.FacilityIssue> facilityIssues() {
        return data.issues.all().stream()
                .sorted(Comparator.comparing(InsFacDomain.FacilityIssue::updatedAt).reversed()).toList();
    }

    void updateIssueStatus(String id, InsFacDomain.IssueStatus status, String notes) {
        data.transaction(() -> {
            InsFacDomain.FacilityIssue issue = facilityIssue(id);
            require(status != null, "Select a status.");
            String checked = status == InsFacDomain.IssueStatus.RESOLVED
                    ? requiredText(notes, "Resolution notes", 1000) : optionalText(notes, "Resolution notes", 1000);
            data.issues.update(new InsFacDomain.FacilityIssue(id, issue.instructorId(), userId, issue.title(),
                    issue.description(), issue.location(), issue.reportedAt(), status, checked, now()));
        });
    }

    List<InsFacDomain.Equipment> equipment() {
        return data.equipment.all().stream()
                .sorted(Comparator.comparing(InsFacDomain.Equipment::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    void addEquipment(String name, String category, int quantity, String description) {
        data.transaction(() -> data.equipment.insert(
                id -> checkedEquipment(id, name, category, quantity, description)));
    }

    void editEquipment(String id, String name, String category, int quantity, String description) {
        data.transaction(() -> {
            requireEquipment(id);
            data.equipment.update(checkedEquipment(id, name, category, quantity, description));
        });
    }

    void deleteEquipment(String id) {
        data.transaction(() -> {
            requireEquipment(id);
            data.equipment.delete(id);
        });
    }

    private void requireEquipment(String id) {
        require(data.equipment.find(id) != null, "This equipment record could not be found.");
    }

    private InsFacDomain.Equipment checkedEquipment(String id, String name, String category, int quantity,
                                              String description) {
        require(quantity >= 0 && quantity <= 1_000_000, "Quantity must be from 0 to 1,000,000.");
        return new InsFacDomain.Equipment(id, requiredText(name, "Equipment name", 100),
                requiredText(category, "Category", 60), quantity,
                optionalText(description, "Description", 500), now());
    }

    /** Extra feature: items at or below this quantity trigger a Low Stock alert. */
    static final int LOW_STOCK_THRESHOLD = 5;

    static String stockStatus(InsFacDomain.Equipment item) {
        if (item.quantity() == 0) {
            return "Out of stock";
        }
        if (item.quantity() <= LOW_STOCK_THRESHOLD) {
            return "Low stock";
        }
        return "In stock";
    }

    /** Extra feature: quick stock restock (+N) or deduction (-N) with non-negative validation. */
    void adjustStock(String id, int delta) {
        data.transaction(() -> {
            InsFacDomain.Equipment current = data.equipment.find(id);
            require(current != null, "This equipment record could not be found.");
            require(delta != 0, "Enter a non-zero adjustment (e.g. +5 or -2).");
            long next = (long) current.quantity() + delta;
            require(next >= 0 && next <= 1_000_000,
                    "Resulting quantity must be between 0 and 1,000,000 (current: " + current.quantity() + ").");
            data.equipment.update(new InsFacDomain.Equipment(current.id(), current.name(),
                    current.category(), (int) next, current.description(), now()));
        });
    }
}
