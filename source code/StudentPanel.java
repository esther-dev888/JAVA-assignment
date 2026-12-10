import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/** Embed this panel after the shared login has authenticated a Student. */
public final class StudentPanel extends JPanel {
    private final StudentService service;
    private final Grid courses = new Grid("Class ID","Instructor ID","Class","Discipline","Date","Start","End","Location","Capacity","Fee (RM)","Status");
    private final Grid bookings = new Grid("Booking ID","Class ID","Class","Date","Start","Booking status","Class status","Fee (RM)");
    private final Grid payments = new Grid("Payment ID","Booking ID","Amount (RM)","Date/time","Method","Status");
    private final Grid ratings = new Grid("Rating ID","Booking ID","Score","Comment","Date/time","Instructor ID","Class");
    private final Grid instructorRatings = new Grid("Instructor ID","Rating count","Average score (/5)");
    private final ProgressPage progress = new ProgressPage();
    public StudentPanel(Path dataDirectory, String authenticatedStudentId) {
        super(new BorderLayout(8,8));
        service = new StudentService(new StudentStore(dataDirectory),authenticatedStudentId);
        add(new JLabel("Student Operations   |   "+authenticatedStudentId),BorderLayout.NORTH);
        var cards = new CardLayout();
        var content = new JPanel(cards);
        var sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar,BoxLayout.Y_AXIS));
        sidebar.setBackground(new Color(23,48,82));
        String[] pages = {"Find classes","My bookings","Payment history","My ratings","Instructor ratings","My training progress"};
        JPanel[] views = {courses,bookings,payments,ratings,instructorRatings,progress};
        for (int i=0;i<pages.length;i++) {
            String name = pages[i];
            content.add(views[i],name);
            var button = new JButton(name);
            button.setFont(new Font("Segoe UI",Font.PLAIN,14));
            button.setBackground(new Color(36,76,125));
            button.setForeground(Color.WHITE);
            button.setMaximumSize(new Dimension(190,42));
            button.addActionListener(e->cards.show(content,name));
            sidebar.add(button);
        }
        add(sidebar,BorderLayout.WEST);
        add(content);
        courses.button("Book selected class",()->act(()->service.book(courses.key())));
        bookings.button("Reschedule",()->act(this::reschedule));
        bookings.button("Cancel booking",()->act(()->{
            String key = bookings.key();
            if (JOptionPane.showConfirmDialog(this,"Cancel "+key+"?","Cancel booking",
                JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION) service.changeBooking(key,null);
        }));
        bookings.button("Record payment",this::recordPayment);
        payments.button("View receipt",()->act(()->showReceipt(payments.key())));
        bookings.button("Rate instructor",()->act(this::rate));
        var refresh = new JButton("Refresh all records");
        refresh.addActionListener(e->act(()->{}));
        add(refresh,BorderLayout.SOUTH);
        act(()->{});
    }
    private String choose(String title,String[] options) {
        return (String) JOptionPane.showInputDialog(this,title,"Student Operations",JOptionPane.QUESTION_MESSAGE,
            null,options,options[0]);
    }
    private void reschedule() throws IOException {
        String key = bookings.key();
        var alternatives = service.classes().stream().filter(c->!c[0].equals(bookings.cell(1))).toList();
        if (alternatives.isEmpty()) throw new IllegalArgumentException("No other future class is available.");
        String[] labels = alternatives.stream().map(c->String.join("   ",c[0],c[2],c[4],c[5],"RM "+c[9])).toArray(String[]::new);
        String picked = choose("Move "+key+" to which class?",labels);
        if (picked!=null) service.changeBooking(key,alternatives.get(List.of(labels).indexOf(picked))[0]);
    }
    private void recordPayment() {
        String[] paymentId = new String[1];
        act(()->{
            String key = bookings.key();
            String method = choose("Record payment of RM "+bookings.cell(7)+" for "+key,
                new String[]{"CASH","CARD","BANK_TRANSFER"});
            if (method!=null) paymentId[0] = service.pay(key,method);
        });
        // Stays null when the payment failed or was cancelled, so no receipt is shown.
        if (paymentId[0]!=null) act(()->showReceipt(paymentId[0]));
    }
    private void showReceipt(String paymentId) throws IOException {
        var lines = new JPanel(new GridLayout(0,2,24,6));
        service.receipt(paymentId).forEach((label,value)->{
            var name = new JLabel(label);
            var text = new JLabel(value);
            if (label.startsWith("Total")) text.setFont(text.getFont().deriveFont(Font.BOLD,16f));
            else text.setFont(text.getFont().deriveFont(Font.PLAIN));
            lines.add(name); lines.add(text);
        });
        var title = new JLabel("Self Defence Academy \u2013 Payment Receipt");
        title.setFont(title.getFont().deriveFont(Font.BOLD,16f));
        var receipt = new JPanel(new BorderLayout(0,14));
        receipt.add(title,BorderLayout.NORTH);
        receipt.add(lines);
        JOptionPane.showMessageDialog(this,receipt,"Payment receipt",JOptionPane.PLAIN_MESSAGE);
    }
    private void rate() throws IOException {
        String key = bookings.key();
        String score = choose("Instructor score for "+key,new String[]{"1","2","3","4","5"});
        if (score==null) return;
        String comment = JOptionPane.showInputDialog(this,"Optional comment","");
        if (comment!=null) service.rate(key,Integer.parseInt(score),comment);
    }
    private void act(StudentStore.Change action) {
        try {
            action.run();
            courses.load(service.classes());
            bookings.load(service.bookings());
            payments.load(service.payments());
            ratings.load(service.ratings());
            instructorRatings.load(service.instructorRatings());
            progress.load(service.progress());
        } catch (IOException | RuntimeException ex) {
            JOptionPane.showMessageDialog(this,ex.getMessage(),"Student Operations",JOptionPane.WARNING_MESSAGE);
        }
    }
    /** Read-only page with the student's own attendance summary. */
    private static final class ProgressPage extends JPanel {
        private final JLabel rate = new JLabel();
        private final JLabel counts = new JLabel();
        private final JLabel warning = new JLabel();
        private final Grid disciplines = new Grid("Discipline","Classes attended");
        ProgressPage() {
            super(new BorderLayout(8,8));
            rate.setFont(rate.getFont().deriveFont(Font.BOLD,24f));
            counts.setFont(counts.getFont().deriveFont(Font.PLAIN,15f));
            warning.setFont(warning.getFont().deriveFont(Font.BOLD,15f));
            warning.setForeground(new Color(180,30,30));
            var top = new JPanel(new GridLayout(0,1,0,4));
            top.setBorder(BorderFactory.createEmptyBorder(10,10,0,10));
            top.add(rate); top.add(counts); top.add(warning);
            add(top,BorderLayout.NORTH);
            add(disciplines);
        }
        void load(StudentService.Progress p) {
            rate.setText(p.total()==0 ? "No attendance yet"
                : String.format("Attendance rate: %.1f%%   (%d of %d classes)",p.rate(),p.attended(),p.total()));
            counts.setText("Present: "+p.present()+"     Late: "+p.late()+"     Absent: "+p.absent());
            warning.setText(p.low() ? "Warning: your attendance is below "+StudentService.MIN_ATTENDANCE+"%." : " ");
            disciplines.load(p.disciplines());
        }
    }
    private static final class Grid extends JPanel {
        private final DefaultTableModel model;
        private final JTable table;
        private final JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        Grid(String... headers) {
            super(new BorderLayout());
            model = new DefaultTableModel(headers,0) {
                @Override public boolean isCellEditable(int row,int column) { return false; }
            };
            table = new JTable(model);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            var sorter = new TableRowSorter<>(model);
            table.setRowSorter(sorter);
            var search = new JTextField(24);
            search.getDocument().addDocumentListener(new DocumentListener() {
                private void update() { sorter.setRowFilter(RowFilter.regexFilter("(?i)"+Pattern.quote(search.getText()))); }
                public void insertUpdate(DocumentEvent e) { update(); }
                public void removeUpdate(DocumentEvent e) { update(); }
                public void changedUpdate(DocumentEvent e) { update(); }
            });
            var bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
            bar.add(new JLabel("Search")); bar.add(search);
            add(bar,BorderLayout.NORTH); add(new JScrollPane(table)); add(actions,BorderLayout.SOUTH);
        }
        void load(List<String[]> rows) {
            model.setRowCount(0);
            for (var r : rows) model.addRow(r);
        }
        String cell(int col) {
            int row = table.getSelectedRow();
            if (row<0) throw new IllegalArgumentException("Select a row first.");
            return (String) model.getValueAt(table.convertRowIndexToModel(row),col);
        }
        String key() { return cell(0); }
        void button(String name,Runnable task) {
            var button = new JButton(name);
            button.addActionListener(e->task.run());
            actions.add(button);
        }
    }
}
