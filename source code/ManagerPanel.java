
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Year;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class ManagerPanel extends JPanel {

    private final UserService service;
    private final Path dataDirectory;
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);

    private JTable adminTable;
    private JTable staffTable;
    private JLabel staffTotalsLabel;

    private static final String PAYMENT_HEADER =
            "payment_id|booking_id|amount|payment_datetime|payment_method|status";

    private static final String BOOKING_HEADER =
            "booking_id|student_id|class_id|booking_datetime|status";

    private static final String CLASS_HEADER =
            "class_id|instructor_id|class_name|discipline|class_date|start_time|end_time|location|capacity|fee|status";

    public ManagerPanel(Path dataDirectory) throws IOException {
        this.dataDirectory = dataDirectory;
        service = new UserService(new UserStore(dataDirectory));

        setLayout(new BorderLayout());

        JPanel sidebar = new JPanel(new GridLayout(0, 1, 5, 5));
        sidebar.setPreferredSize(new Dimension(190, 0));
        sidebar.setBackground(new Color(25, 45, 75));

        JLabel heading = new JLabel("  MANAGER MENU");
        heading.setForeground(Color.WHITE);
        sidebar.add(heading);

        addMenuButton(sidebar, "Manage Administrators",
                "administrators");
        addMenuButton(sidebar, "Staff Report", "staff");
        addMenuButton(sidebar, "Revenue Report", "revenue");

        content.add(createAdminPage(), "administrators");
        content.add(createStaffPage(), "staff");
        content.add(createRevenuePage(), "revenue");

        add(sidebar, BorderLayout.WEST);
        add(content, BorderLayout.CENTER);

        cards.show(content, "administrators");
    }

    private void addMenuButton(JPanel sidebar, String label, String page) {
        JButton button = new JButton(label);
        button.addActionListener(e -> cards.show(content, page));
        sidebar.add(button);
    }

    private JPanel createAdminPage() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel title = new JLabel("Manage Administrators");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        panel.add(title, BorderLayout.NORTH);

        adminTable = new JTable();
        panel.add(new JScrollPane(adminTable), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));

        JButton add = new JButton("Add Administrator");
        JButton update = new JButton("Update Selected");
        JButton delete = new JButton("Delete Selected");
        JButton refresh = new JButton("Refresh");

        add.addActionListener(e -> addAdministrator());
        update.addActionListener(e -> updateAdministrator());
        delete.addActionListener(e -> deleteAdministrator());
        refresh.addActionListener(e -> refreshAdmins());

        controls.add(add);
        controls.add(update);
        controls.add(delete);
        controls.add(refresh);

        panel.add(controls, BorderLayout.SOUTH);

        refreshAdmins();
        return panel;
    }

    private void refreshAdmins() {
        try {
            List<String[]> users = service.getUsers("ADMINISTRATOR");

            DefaultTableModel model = new DefaultTableModel(
                    new String[]{"ID", "Username", "Full Name",
                        "Email", "Phone", "Status"}, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

            for (String[] user : users) {
                model.addRow(new Object[]{
                    user[0], user[1], user[4],
                    user[6], user[7], user[8]
                });
            }

            adminTable.setModel(model);

        } catch (IOException ex) {
            showError(ex);
        }
    }

    private void addAdministrator() {
        JTextField username = new JTextField();
        JPasswordField password = new JPasswordField();
        JTextField name = new JTextField();
        JTextField email = new JTextField();
        JTextField phone = new JTextField();

        Object[] fields = {
            "Username:", username,
            "Password:", password,
            "Full name:", name,
            "Email:", email,
            "Phone number:", phone
        };

        int result = JOptionPane.showConfirmDialog(
                this, fields, "Add Administrator",
                JOptionPane.OK_CANCEL_OPTION);

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            service.addUser("ADMINISTRATOR",
                    username.getText(),
                    new String(password.getPassword()),
                    name.getText(), email.getText(), phone.getText());

            refreshAdmins();
            JOptionPane.showMessageDialog(this,
                    "Administrator added successfully.");

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private String selectedAdminId() {
        int row = adminTable.getSelectedRow();

        if (row == -1) {
            JOptionPane.showMessageDialog(this,
                    "Please select an administrator first.");
            return null;
        }

        return adminTable.getValueAt(row, 0).toString();
    }

    private void updateAdministrator() {
        String id = selectedAdminId();
        if (id == null) return;

        int row = adminTable.getSelectedRow();

        String name = JOptionPane.showInputDialog(
                this, "Full name:",
                adminTable.getValueAt(row, 2));

        if (name == null) return;

        String email = JOptionPane.showInputDialog(
                this, "Email:", adminTable.getValueAt(row, 3));

        if (email == null) return;

        String phone = JOptionPane.showInputDialog(
                this, "Phone:", adminTable.getValueAt(row, 4));

        if (phone == null) return;

        String status = JOptionPane.showInputDialog(
                this, "Status (ACTIVE or INACTIVE):",
                adminTable.getValueAt(row, 5));

        if (status == null) return;

        try {
            if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
                throw new IllegalArgumentException(
                        "Status must be ACTIVE or INACTIVE.");
            }

            service.updateUser(id, name, email, phone, status);
            refreshAdmins();

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void deleteAdministrator() {
        String id = selectedAdminId();
        if (id == null) return;

        int confirm = JOptionPane.showConfirmDialog(
                this, "Delete administrator " + id + "?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);

        if (confirm != JOptionPane.YES_OPTION) return;

        try {
            service.deleteUser(id);
            refreshAdmins();

        } catch (Exception ex) {
            showError(ex);
        }
    }

    private JPanel createStaffPage() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel title = new JLabel("Staff Report");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));

        staffTotalsLabel = new JLabel("Staff totals: Loading...");

        JPanel heading = new JPanel(new GridLayout(2, 1, 5, 5));
        heading.add(title);
        heading.add(staffTotalsLabel);

        panel.add(heading, BorderLayout.NORTH);

        staffTable = new JTable();
        panel.add(new JScrollPane(staffTable), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));

        JComboBox<String> role = new JComboBox<>(new String[]{
            "ALL", "ADMINISTRATOR", "INSTRUCTOR",
            "FACILITIES_OFFICER", "ATTENDANCE_OFFICER"
        });

        JTextField search = new JTextField(15);
        JButton find = new JButton("Search / Filter");
        JButton refresh = new JButton("Refresh");

        find.addActionListener(e ->
                refreshStaff(search.getText(),
                        role.getSelectedItem().toString()));

        refresh.addActionListener(e -> {
            search.setText("");
            role.setSelectedItem("ALL");
            refreshStaff("", "ALL");
        });

        controls.add(new JLabel("Search name or ID:"));
        controls.add(search);
        controls.add(new JLabel("Role:"));
        controls.add(role);
        controls.add(find);
        controls.add(refresh);

        panel.add(controls, BorderLayout.SOUTH);

        refreshStaff("", "ALL");
        return panel;
    }

    private void refreshStaff(String keyword, String role) {
        try {
            List<String[]> users = service.searchUsers(keyword,
                    role.equals("ALL") ? null : role);

            DefaultTableModel model = new DefaultTableModel(
                    new String[]{"ID", "Full Name", "Role",
                        "Email", "Phone", "Status"}, 0);

            int[] totals = new int[4];

            for (String[] user : users) {
                if (user[5].equals("MANAGER")
                        || user[5].equals("STUDENT")) {
                    continue;
                }

                model.addRow(new Object[]{
                    user[0], user[4], user[5],
                    user[6], user[7], user[8]
                });

                switch (user[5]) {
                    case "ADMINISTRATOR": totals[0]++; break;
                    case "INSTRUCTOR": totals[1]++; break;
                    case "FACILITIES_OFFICER": totals[2]++; break;
                    case "ATTENDANCE_OFFICER": totals[3]++; break;
                }
            }

            staffTable.setModel(model);

            staffTotalsLabel.setText(
                    "Administrators: " + totals[0]
                    + " | Instructors: " + totals[1]
                    + " | Facilities Officers: " + totals[2]
                    + " | Attendance Officers: " + totals[3]);

        } catch (IOException ex) {
            showError(ex);
        }
    }

    private JPanel createRevenuePage() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JLabel title = new JLabel("Revenue Report");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT));

        JComboBox<String> period = new JComboBox<>(
                new String[]{"All Time", "Monthly", "Yearly"});

        JTextField dateField = new JTextField(8);
        dateField.setToolTipText("Monthly: yyyy-MM | Yearly: yyyy");

        JButton generateButton = new JButton("Generate Report");

        filters.add(new JLabel("Period:"));
        filters.add(period);
        filters.add(new JLabel("Date:"));
        filters.add(dateField);
        filters.add(generateButton);

        JLabel revenueLabel = new JLabel("Total Revenue: 0.00");
        JLabel registrationsLabel = new JLabel("Registrations: 0");

        JPanel results = new JPanel(new GridLayout(2, 1, 5, 5));
        results.add(revenueLabel);
        results.add(registrationsLabel);

        generateButton.addActionListener(e -> {
            try {
                String selectedPeriod =
                        period.getSelectedItem().toString();
                String selectedDate = dateField.getText().trim();

                validatePeriod(selectedPeriod, selectedDate);

                double revenue = calculateRevenue(
                        selectedPeriod, selectedDate);

                int registrations = countRegistrations(
                        selectedPeriod, selectedDate);

                revenueLabel.setText(
                        String.format("Total Revenue: %.2f", revenue));

                registrationsLabel.setText(
                        "Registrations: " + registrations);

            } catch (Exception ex) {
                showError(ex);
            }
        });

        panel.add(title, BorderLayout.NORTH);
        panel.add(filters, BorderLayout.CENTER);
        panel.add(results, BorderLayout.SOUTH);

        return panel;
    }

    private void validatePeriod(String period, String date)
            throws IOException {

        if (period.equals("Monthly")) {
            try {
                YearMonth.parse(date);
            } catch (Exception ex) {
                throw new IOException(
                        "Enter a valid month in yyyy-MM format.");
            }
        }

        if (period.equals("Yearly")) {
            try {
                Year.parse(date);
            } catch (Exception ex) {
                throw new IOException(
                        "Enter a valid year in yyyy format.");
            }
        }
    }

    private boolean matchesPeriod(
            String dateTime, String period, String date) {

        if (period.equals("All Time")) {
            return true;
        }

        if (dateTime == null || dateTime.length() < 7) {
            return false;
        }

        if (period.equals("Monthly")) {
            return dateTime.startsWith(date);
        }

        if (period.equals("Yearly")) {
            return dateTime.startsWith(date);
        }

        return false;
    }

    private double calculateRevenue(String period, String date)
            throws IOException {

        List<String[]> payments = readDataFile(
                "payments.txt", PAYMENT_HEADER, 6);

        double total = 0.0;

        for (String[] payment : payments) {
            if (!payment[5].equals("PAID")) {
                continue;
            }

            if (!matchesPeriod(payment[3], period, date)) {
                continue;
            }

            try {
                total += Double.parseDouble(payment[2]);
            } catch (NumberFormatException ex) {
                throw new IOException(
                        "Invalid payment amount for " + payment[0]);
            }
        }

        return total;
    }

    private int countRegistrations(String period, String date)
            throws IOException {

        List<String[]> bookings = readDataFile(
                "bookings.txt", BOOKING_HEADER, 5);

        List<String[]> classes = readDataFile(
                "classes.txt", CLASS_HEADER, 11);

        Set<String> classIds = new HashSet<>();

        for (String[] classRecord : classes) {
            classIds.add(classRecord[0]);
        }

        int total = 0;

        for (String[] booking : bookings) {
            if (!booking[4].equals("BOOKED")) {
                continue;
            }

            if (!classIds.contains(booking[2])) {
                continue;
            }

            if (!matchesPeriod(booking[3], period, date)) {
                continue;
            }

            total++;
        }

        return total;
    }

    private List<String[]> readDataFile(
            String fileName, String expectedHeader, int expectedFields)
            throws IOException {

        Path file = dataDirectory.resolve(fileName);

        if (!Files.exists(file)) {
            throw new IOException("File not found: " + fileName);
        }

        List<String> lines = Files.readAllLines(
                file, StandardCharsets.UTF_8);

        if (lines.isEmpty() || !lines.get(0).equals(expectedHeader)) {
            throw new IOException(
                    "Invalid header in " + fileName);
        }

        java.util.ArrayList<String[]> records =
                new java.util.ArrayList<>();

        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) {
                continue;
            }

            String[] fields = lines.get(i).split("\\|", -1);

            if (fields.length != expectedFields) {
                throw new IOException(
                        "Invalid record in " + fileName
                        + " at line " + (i + 1));
            }

            records.add(fields);
        }

        return records;
    }

    private void showError(Exception ex) {
        JOptionPane.showMessageDialog(this,
                ex.getMessage(), "Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
