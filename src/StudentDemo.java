import java.nio.file.Path;
import javax.swing.*;

public class StudentDemo {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(()->{
            var frame = new JFrame("SDAMS | Student demo");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new StudentPanel(Path.of("demo-data"),"STU001"));
            frame.setSize(1080,540);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
