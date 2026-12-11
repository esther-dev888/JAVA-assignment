import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/** Unified entry point for SDAMS: authenticates users and loads only their role-specific workspace. */
public final class SDAMSApp {

    private final Path dataDirectory;
    private final AuthService authService;

    public SDAMSApp(Path dataDirectory) throws IOException {
        this.dataDirectory = dataDirectory;
        this.authService = new AuthService(dataDirectory);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            InsFacWorkspace.Theme.install();
            try {
                Path dataDir = resolveDataDirectory(args);
                new SDAMSApp(dataDir).showLogin();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(
                        null,
                        "Unable to start SDAMS: " + ex.getMessage(),
                        "Startup Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void showLogin() {
        JFrame loginFrame = new JFrame("SDAMS | Login");
        loginFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        loginFrame.setResizable(false);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBorder(BorderFactory.createEmptyBorder(28, 36, 28, 36));
        root.setBackground(Color.WHITE);

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setOpaque(false);
        JLabel title = new JLabel("Self Defence Academy Management System");
        title.setFont(new Font("SansSerif", Font.BOLD, 18));
        title.setForeground(new Color(0x1E, 0x3A, 0x5F));
        JLabel subtitle = new JLabel("Sign in with your assigned academy account");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        subtitle.setForeground(new Color(0x47, 0x55, 0x69));
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 0, 6, 12);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField usernameField = new JTextField(20);
        JPasswordField passwordField = new JPasswordField(20);
        JLabel errorLabel = new JLabel(" ");
        errorLabel.setForeground(new Color(0xB9, 0x1C, 0x1C));
        errorLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        form.add(new JLabel("Username"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        form.add(usernameField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        form.add(new JLabel("Password"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        form.add(passwordField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        form.add(errorLabel, gbc);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton exitButton = new JButton("Exit");
        JButton loginButton = new JButton("Sign In");
        loginButton.setBackground(new Color(0x1E, 0x3A, 0x5F));
        loginButton.setForeground(Color.WHITE);
        footer.add(exitButton);
        footer.add(loginButton);

        Runnable attemptLogin = () -> {
            errorLabel.setText(" ");
            try {
                AuthService.AuthenticatedUser user = authService.authenticate(
                        usernameField.getText(), passwordField.getPassword());
                loginFrame.dispose();
                openRoleWorkspace(user);
            } catch (IllegalArgumentException ex) {
                errorLabel.setText(ex.getMessage());
                passwordField.setText("");
                passwordField.requestFocusInWindow();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(
                        loginFrame,
                        "Authentication error: " + ex.getMessage(),
                        "Login Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        };

        loginButton.addActionListener(e -> attemptLogin.run());
        passwordField.addActionListener(e -> attemptLogin.run());
        usernameField.addActionListener(e -> passwordField.requestFocusInWindow());
        exitButton.addActionListener(e -> loginFrame.dispose());

        root.add(header, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);

        loginFrame.setContentPane(root);
        loginFrame.getRootPane().setDefaultButton(loginButton);
        loginFrame.pack();
        loginFrame.setMinimumSize(new Dimension(440, 260));
        loginFrame.setLocationRelativeTo(null);
        loginFrame.setVisible(true);
    }

    private void openRoleWorkspace(AuthService.AuthenticatedUser user) throws IOException {
        JPanel rolePanel = createRolePanel(user);

        JFrame mainFrame = new JFrame("SDAMS | " + user.roleDisplayName());
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(new Color(0x1E, 0x3A, 0x5F));
        topBar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JLabel userInfo = new JLabel(
                "Signed in as " + user.fullName() + " (" + user.userId() + ")  |  " + user.roleDisplayName());
        userInfo.setForeground(Color.WHITE);
        userInfo.setFont(new Font("SansSerif", Font.BOLD, 13));

        JButton logoutButton = new JButton("Logout");
        logoutButton.addActionListener(e -> {
            int choice = JOptionPane.showConfirmDialog(
                    mainFrame,
                    "Sign out and return to the login screen?",
                    "Confirm Logout",
                    JOptionPane.YES_NO_OPTION);
            if (choice == JOptionPane.YES_OPTION) {
                mainFrame.dispose();
                showLogin();
            }
        });

        topBar.add(userInfo, BorderLayout.WEST);
        topBar.add(logoutButton, BorderLayout.EAST);

        JPanel container = new JPanel(new BorderLayout());
        container.add(topBar, BorderLayout.NORTH);
        container.add(rolePanel, BorderLayout.CENTER);

        mainFrame.setContentPane(container);
        mainFrame.setSize(1240, 700);
        mainFrame.setLocationRelativeTo(null);
        mainFrame.setVisible(true);
    }

    private JPanel createRolePanel(AuthService.AuthenticatedUser user) throws IOException {
        return switch (user.role()) {
            case "MANAGER" -> new ManagerPanel(dataDirectory);
            case "ADMINISTRATOR" -> new AdminPanel(dataDirectory);
            case "STUDENT" -> new StudentPanel(dataDirectory, user.userId());
            case "INSTRUCTOR" -> new InstructorPanel(dataDirectory, user.userId());
            case "FACILITIES_OFFICER" -> new FacilitiesPanel(dataDirectory, user.userId());
            case "ATTENDANCE_OFFICER" -> new AttendancePanel(dataDirectory, user.userId());
            default -> throw new IllegalArgumentException("Unsupported user role: " + user.role());
        };
    }

    private static Path resolveDataDirectory(String[] args) {
        if (args != null && args.length > 0 && !args[0].isBlank()) {
            return Path.of(args[0]);
        }
        Path local = Path.of("demo-data");
        if (Files.isDirectory(local)) {
            return local;
        }
        Path parent = Path.of("..", "demo-data");
        if (Files.isDirectory(parent)) {
            return parent.normalize();
        }
        return local;
    }
}
