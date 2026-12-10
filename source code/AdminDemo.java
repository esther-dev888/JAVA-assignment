
import java.nio.file.Path;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class AdminDemo {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                JFrame frame = new JFrame("SDAMS | Administrator");
                frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

                frame.setContentPane(
                        new AdminPanel(Path.of(
                                "/Users/nishantkadian/Documents/GitHub/JAVA-assignment/demo-data")));

                frame.setSize(1200, 650);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

            } catch (Exception ex) {
                JOptionPane.showMessageDialog(null,
                        ex.getMessage(), "Startup Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
