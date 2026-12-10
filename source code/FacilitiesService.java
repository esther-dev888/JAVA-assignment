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
}
