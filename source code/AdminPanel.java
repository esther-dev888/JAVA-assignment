
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class AdminPanel extends JPanel {

    private final UserService service;
    private final Path dataDirectory;
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);

    private JTable staffTable;
    private JTable studentTable;
    private JTable paymentTable;

    private JTextField staffSearch;
    private JTextField studentSearch;
    private JTextField paymentSearch;

    private JComboBox<String> staffRole;

    public AdminPanel(Path dataDirectory) throws IOException {
        this.dataDirectory = dataDirectory;
        service = new UserService(new UserStore(dataDirectory));

        setLayout(new BorderLayout());

        JPanel sidebar = new JPanel(new GridLayout(0, 1, 5, 5));
        sidebar.setPreferredSize(new Dimension(190, 0));
        sidebar.setBackground(new Color(25, 45, 75));

        JLabel heading = new JLabel("  ADMIN MENU");
        heading.setForeground(Color.WHITE);
        sidebar.add(heading);

        addMenuButton(sidebar, "Manage Staff", "staff");
        addMenuButton(sidebar, "Manage Students", "students");
        addMenuButton(sidebar, "Payment Records", "payments");

        content.add(createUserPage(false), "staff");
        content.add(createUserPage(true), "students");
        content.add(createPaymentPage(), "payments");

        add(sidebar, BorderLayout.WEST);
        add(content, BorderLayout.CENTER);

        cards.show(content, "staff");
    }

    private void addMenuButton(JPanel sidebar, String label, String page) {
        JButton button = new JButton(label);
        button.addActionListener(e -> cards.show(content, page));
        sidebar.add(button);
    }

    private JPanel createUserPage(boolean students) {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        String title = students ? "Manage Students" : "Manage Staff";

        JLabel heading = new JLabel(title);
        heading.setFont(new Font("Segoe UI", Font.BOLD, 22));
        panel.add(heading, BorderLayout.NORTH);

        JTable table = new JTable();
        if (students) {
            studentTable = table;
        } else {
            staffTable = table;
        }

        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));

        JTextField search = new JTextField(12);
        if (students) {
            studentSearch = search;
        } else {
            staffSearch = search;
        }

        JButton find = new JButton("Search");
        JButton add = new JButton("Add");
        JButton update = new JButton("Update Selected");
        JButton delete = new JButton("Delete Selected");
        JButton refresh = new JButton("Refresh");

        if (!students) {
            staffRole = new JComboBox<>(new String[]{
                "ALL", "INSTRUCTOR", "FACILITIES_OFFICER"
            });
            controls.add(new JLabel("Role:"));
            controls.add(staffRole);
        }

        controls.add(new JLabel("Search name or ID:"));
        controls.add(search);
        controls.add(find);
        controls.add(add);
        controls.add(update);
        controls.add(delete);
        controls.add(refresh);

        find.addActionListener(e -> refreshUserTable(students));
        add.addActionListener(e -> addUser(students));
        update.addActionListener(e -> updateUser(students));
        delete.addActionListener(e -> deleteUser(students));

        refresh.addActionListener(e -> {
            search.setText("");
            if (!students) {
                staffRole.setSelectedItem("ALL");
            }
            refreshUserTable(students);
        });

        panel.add(controls, BorderLayout.SOUTH);

        refreshUserTable(students);
        return panel;
    }

    private void refreshUserTable(boolean students) {
        try {
            String keyword = students
                    ? studentSearch.getText()
                    : staffSearch.getText();

            String role = students ? "STUDENT"
                    : staffRole.getSelectedItem().toString();

            List<String[]> users = service.searchUsers(
                    keyword, role.equals("ALL") ? null : role);

            DefaultTableModel model = new DefaultTableModel(
                    new String[]{"ID", "Username", "Full Name",
                        "Role", "Email", "Phone", "Status"}, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

            for (String[] user : users) {
                if (students && !user[5].equals("STUDENT")) {
                    continue;
                }

                if (!students
                        && !user[5].equals("INSTRUCTOR")
                        && !user[5].equals("FACILITIES_OFFICER")) {
                    continue;
                }

                model.addRow(new Object[]{
                    user[0], user[1], user[4],
                    user[5], user[6], user[7], user[8]
                });
            }

            if (students) {
                studentTable.setModel(model);
            } else {
                staffTable.setModel(model);
            }

        } catch (IOException ex) {
            showError(ex);
        }
    }

    private void addUser(boolean students) {
        JTextField username = new JTextField();
        JPasswordField password = new JPasswordField();
        JTextField name = new JTextField();
        JTextField email = new JTextField();
        JTextField phone = new JTextField();

        JComboBox<String> role = new JComboBox<>();

        if (students) {
            role.addItem("STUDENT");
        } else {
            role.addItem("INSTRUCTOR");
            role.addItem("FACILITIES_OFFICER");
        }

        Object[] fields = {
            "Username:", username,
            "Password:", password,
            "Full name:", name,
            "Email:", email,
            "Phone:", phone,
            "Role:", role
        };

        int result = JOptionPane.showConfirmDialog(
                this, fields, "Add " + (students ? "Student" : "Staff"),
                JOptionPane.OK_CANCEL_OPTION);

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            service.addUser(
                    role.getSelectedItem().toString(),
                    username.getText(),
                    new String(password.getPassword()),
                    name.getText(), email.getText(), phone.getText());

            refreshUserTable(students);

            JOptionPane.showMessageDialog(this,
                    "Account added successfully.");

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private String selectedId(boolean students) {
        JTable table = students ? studentTable : staffTable;
        int row = table.getSelectedRow();

        if (row == -1) {
            JOptionPane.showMessageDialog(this,
                    "Please select a record first.");
            return null;
        }

        return table.getValueAt(row, 0).toString();
    }

    private void updateUser(boolean students) {
        JTable table = students ? studentTable : staffTable;
        String id = selectedId(students);

        if (id == null) return;

        int row = table.getSelectedRow();

        String name = JOptionPane.showInputDialog(
                this, "Full name:", table.getValueAt(row, 2));
        if (name == null) return;

        String email = JOptionPane.showInputDialog(
                this, "Email:", table.getValueAt(row, 4));
        if (email == null) return;

        String phone = JOptionPane.showInputDialog(
                this, "Phone:", table.getValueAt(row, 5));
        if (phone == null) return;

        String status = JOptionPane.showInputDialog(
                this, "Status (ACTIVE or INACTIVE):",
                table.getValueAt(row, 6));
        if (status == null) return;

        try {
            if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
                throw new IllegalArgumentException(
                        "Status must be ACTIVE or INACTIVE.");
            }

            service.updateUser(id, name, email, phone, status);
            refreshUserTable(students);

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void deleteUser(boolean students) {
        String id = selectedId(students);
        if (id == null) return;

        int confirm = JOptionPane.showConfirmDialog(
                this, "Delete account " + id + "?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);

        if (confirm != JOptionPane.YES_OPTION) return;

        try {
            service.deleteUser(id);
            refreshUserTable(students);

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private JPanel createPaymentPage() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel heading = new JLabel("Payment Records");
        heading.setFont(new Font("Segoe UI", Font.BOLD, 22));
        panel.add(heading, BorderLayout.NORTH);

        paymentTable = new JTable();
        panel.add(new JScrollPane(paymentTable), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));

        paymentSearch = new JTextField(20);
        JButton search = new JButton("Search");
        JButton refresh = new JButton("Refresh");

        controls.add(new JLabel("Search payment:"));
        controls.add(paymentSearch);
        controls.add(search);
        controls.add(refresh);

        search.addActionListener(e -> refreshPayments());
        refresh.addActionListener(e -> {
            paymentSearch.setText("");
            refreshPayments();
        });

        panel.add(controls, BorderLayout.SOUTH);

        refreshPayments();
        return panel;
    }

    private void refreshPayments() {
        try {
            Path file = dataDirectory.resolve("payments.txt");

            if (!Files.exists(file)) {
                paymentTable.setModel(new DefaultTableModel(
                        new String[]{"Payment Records"}, 0));
                return;
            }

            List<String> lines = Files.readAllLines(
                    file, StandardCharsets.UTF_8);

            if (lines.isEmpty()) return;

            String[] headers = lines.get(0).split("\\|", -1);

            DefaultTableModel model = new DefaultTableModel(headers, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

            String keyword = paymentSearch.getText().toLowerCase();

            for (int i = 1; i < lines.size(); i++) {
                if (lines.get(i).isBlank()) continue;

                String[] fields = lines.get(i).split("\\|", -1);

                if (fields.length != headers.length) {
                    continue;
                }

                if (lines.get(i).toLowerCase().contains(keyword)) {
                    model.addRow(fields);
                }
            }

            paymentTable.setModel(model);

        } catch (IOException ex) {
            showError(ex);
        }
    }

    private void showError(Exception ex) {
        JOptionPane.showMessageDialog(this,
                ex.getMessage(), "Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
