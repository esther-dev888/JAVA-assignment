import javax.swing.*;
import java.nio.file.Path;

public final class AttendanceDemo {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(()->{
            var frame=new JFrame("SDAMS | Attendance Officer");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new AttendancePanel(Path.of("demo-data"),"ATT001"));
            frame.setSize(1120,550);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
