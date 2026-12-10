import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

public final class InstructorDemo {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            InsFacWorkspace.Theme.install();
            JFrame frame = new JFrame("SDAMS | Instructor");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new InstructorPanel(Path.of("demo-data"), "INS001"));
            frame.setSize(1200, 620);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
