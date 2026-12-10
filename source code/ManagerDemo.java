
import java.nio.file.Path;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.JOptionPane;

public class ManagerDemo {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                JFrame frame = new JFrame("SDAMS | Manager");
                frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

                frame.setContentPane(
                        new ManagerPanel(Path.of(
                                "/Users/nishantkadian/Documents/GitHub/JAVA-assignment/demo-data")));

                frame.setSize(1100, 650);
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
