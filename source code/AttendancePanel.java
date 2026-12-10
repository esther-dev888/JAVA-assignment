import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;

public final class AttendancePanel extends JPanel {
    private final AttendanceService service;
    private AttendanceService.Snapshot data=new AttendanceService.Snapshot(List.of(),List.of(),List.of());
    private final JComboBox<AttendanceService.Course> courses=new JComboBox<>();
    private final JComboBox<AttendanceService.Status> status=new JComboBox<>(AttendanceService.Status.values());
    private final JComboBox<String> groups=new JComboBox<>(new String[]{"Student","Class"});
    private final Grid roster=new Grid("Booking ID","Student ID","Attendance");
    private final Grid records=new Grid("Attendance ID","Student ID","Class ID","Class","Instructor ID","Discipline","Date","Status","Officer ID","Recorded","Updated");
    private final Grid summary=new Grid("Student / class","Present","Absent","Late","Total marked");
    private final Grid pending=new Grid("Class ID","Class","Date","End time","Students not marked");
    private final JLabel pendingTotal=new JLabel();
    private final JPanel pages=new JPanel(new CardLayout());
    private final JLabel message=new JLabel(" ");
    public AttendancePanel(Path directory,String authenticatedOfficerId) {
        super(new BorderLayout(8,8));
        service=new AttendanceService(directory,authenticatedOfficerId);
        var header=new JPanel(new BorderLayout());
        header.add(new JLabel("Attendance Officer   |   "+authenticatedOfficerId),BorderLayout.WEST);
        var refresh=new JButton("Refresh data");
        refresh.addActionListener(e->refresh());
        header.add(refresh,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);
        var menu=new JPanel();
        menu.setLayout(new BoxLayout(menu,BoxLayout.Y_AXIS));
        menu.setBackground(new Color(23,48,82));
        String[] titles={"Class attendance","Attendance records","Attendance report","Pending attendance"};
        Grid[] grids={roster,records,summary,pending};
        for (int i=0;i<titles.length;i++) {
            String title=titles[i];
            pages.add(grids[i],title);
            var button=new JButton(title);
            button.setFont(new Font("Segoe UI",Font.PLAIN,14));
            button.setBackground(new Color(36,76,125)); button.setForeground(Color.WHITE);
            button.setMaximumSize(new Dimension(190,42));
            button.addActionListener(e->showPage(title));
            menu.add(button);
        }
        roster.controls.add(new JLabel("Class")); roster.controls.add(courses);
        courses.addActionListener(e->showRoster());
        var actions=new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(new JLabel("Attendance")); actions.add(status);
        var save=new JButton("Save selected student's attendance");
        save.addActionListener(e->save());
        actions.add(save); roster.add(actions,BorderLayout.SOUTH);
        summary.controls.add(new JLabel("Group by")); summary.controls.add(groups);
        groups.addActionListener(e->showSummary());
        pendingTotal.setFont(pendingTotal.getFont().deriveFont(Font.BOLD,16f));
        pending.controls.add(pendingTotal);
        var mark=new JButton("Mark attendance for selected class");
        mark.addActionListener(e->openPendingClass());
        var pendingActions=new JPanel(new FlowLayout(FlowLayout.LEADING));
        pendingActions.add(mark); pending.add(pendingActions,BorderLayout.SOUTH);
        add(menu,BorderLayout.WEST); add(pages); add(message,BorderLayout.SOUTH);
        refresh();
    }
    private void refresh() {
        try {
            var selected=(AttendanceService.Course)courses.getSelectedItem();
            data=service.load();
            courses.removeAllItems();
            for(var c:data.courses()) {
                courses.addItem(c);
                if(selected!=null && selected.id().equals(c.id())) courses.setSelectedItem(c);
            }
            showRoster();
            records.model.setRowCount(0);
            for(var e:data.records()) {
                var c=e.course(); var m=e.mark();
                records.model.addRow(new Object[]{m[0],e.student(),c.id(),c.name(),c.instructor(),c.discipline(),c.date(),e.status(),m[2],m[4],m[5]});
            }
            showSummary(); showPending(); message.setText("Data refreshed.");
        } catch(IOException | RuntimeException ex) { error(ex); }
    }
    private void showRoster() {
        roster.model.setRowCount(0);
        var selected=courses.getSelectedItem();
        for(var e:data.roster()) if(e.course().equals(selected))
            roster.model.addRow(new Object[]{e.booking(),e.student(),e.status()});
    }
    private void showPage(String title) { ((CardLayout)pages.getLayout()).show(pages,title); }
    private void showPending() {
        var list=AttendanceService.pending(data.roster());
        pendingTotal.setText(list.isEmpty() ? "No pending attendance"
            : list.size()+(list.size()==1 ? " class pending" : " classes pending"));
        pending.model.setRowCount(0);
        for(var p:list) {
            var c=p.course();
            pending.model.addRow(new Object[]{c.id(),c.name(),c.date(),c.end(),p.unmarked()});
        }
    }
    /** Opens the Class attendance page with the selected pending class already chosen. */
    private void openPendingClass() {
        int row=pending.table.getSelectedRow();
        if(row<0) { error(new IllegalArgumentException("Select a class first.")); return; }
        Object id=pending.model.getValueAt(pending.table.convertRowIndexToModel(row),0);
        for(var c:data.courses()) if(c.id().equals(id)) courses.setSelectedItem(c);
        message.setText(" "); showPage("Class attendance");
    }
    private void showSummary() {
        summary.model.setRowCount(0);
        AttendanceService.report(data.records(),groups.getSelectedIndex()==0).forEach((key,n)->
            summary.model.addRow(new Object[]{key,n[0],n[1],n[2],Arrays.stream(n).sum()}));
    }
    private void save() {
        int row=roster.table.getSelectedRow();
        if(row<0) { message.setText("Select a student in the class roster first."); return; }
        String id=(String)roster.table.getValueAt(row,0);
        var entry=data.roster().stream().filter(e->e.booking().equals(id)).findFirst().orElseThrow();
        try {
            service.record(entry,(AttendanceService.Status)status.getSelectedItem());
            refresh();
            if(message.getText().equals("Data refreshed.")) message.setText("Attendance saved for "+entry.student()+".");
        } catch(IOException | RuntimeException ex) { error(ex); }
    }
    private void error(Exception ex) {
        message.setText(ex.getMessage());
        JOptionPane.showMessageDialog(this,ex.getMessage(),"Attendance Officer",JOptionPane.WARNING_MESSAGE);
    }
    private static final class Grid extends JPanel {
        final JPanel controls=new JPanel(new FlowLayout(FlowLayout.LEADING));
        final DefaultTableModel model;
        final JTable table;
        Grid(String... headers) {
            super(new BorderLayout());
            model=new DefaultTableModel(headers,0) {
                public boolean isCellEditable(int row,int column) { return false; }
            };
            table=new JTable(model);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            var sorter=new TableRowSorter<>(model);
            table.setRowSorter(sorter);
            var search=new JTextField(15);
            var fields=new JComboBox<String>();
            fields.addItem("All fields");
            for(String h:headers) fields.addItem(h);
            Runnable filter=()->{
                String pattern="(?i)"+Pattern.quote(search.getText());
                int column=fields.getSelectedIndex()-1;
                sorter.setRowFilter(column<0 ? RowFilter.regexFilter(pattern) : RowFilter.regexFilter(pattern,column));
            };
            search.getDocument().addDocumentListener(new DocumentListener(){
                public void insertUpdate(DocumentEvent e){ filter.run(); }
                public void removeUpdate(DocumentEvent e){ filter.run(); }
                public void changedUpdate(DocumentEvent e){ filter.run(); }
            });
            fields.addActionListener(e->filter.run());
            var bar=new JPanel(new GridLayout(0,1));
            bar.add(controls);
            var searchBar=new JPanel(new FlowLayout(FlowLayout.LEADING));
            searchBar.add(new JLabel("Search")); searchBar.add(fields); searchBar.add(search);
            bar.add(searchBar);
            add(bar,BorderLayout.NORTH); add(new JScrollPane(table));
        }
    }
}
