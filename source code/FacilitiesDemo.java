import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

public final class FacilitiesDemo {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            InsFacWorkspace.Theme.install();
            JFrame frame = new JFrame("SDAMS | Facilities Officer");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new FacilitiesPanel(Path.of("demo-data"), "FAC001"));
            frame.setSize(1200, 620);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
