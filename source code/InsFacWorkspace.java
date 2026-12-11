import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;

/** Common layout and behaviour of the Instructor and Facilities Officer panels. */
@SuppressWarnings("serial")
abstract class InsFacWorkspace extends JPanel {
    private final JPanel navigation = Theme.panel(new BorderLayout());
    private final JPanel pageButtons = Theme.panel(new GridLayout(0, 1, 0, 4));
    private final JPanel content = Theme.panel(new CardLayout());
    private final ButtonGroup group = new ButtonGroup();
    private final List<Page> pages = new ArrayList<>();
    private Page current;

    private record Page(String title, JToggleButton button, Runnable load) {
    }

    InsFacWorkspace() {
        super(new BorderLayout());
        setBackground(Theme.BACKGROUND);
        navigation.setOpaque(true);
        navigation.setBackground(Theme.SURFACE);
        navigation.setPreferredSize(new Dimension(210, 0));
        navigation.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.LINE), Theme.padding(19, 11, 12, 11)));
        navigation.add(pageButtons, BorderLayout.NORTH);
        add(navigation, BorderLayout.WEST);
        add(content, BorderLayout.CENTER);
    }

    final void start() {
        showPage(pages.get(0));
    }

    protected final void addPage(String title, JComponent body, Runnable load) {
        addPage(title, "", body, load);
    }

    protected final void addPage(String title, String instructions, JComponent body, Runnable load) {
        JToggleButton item = new JToggleButton(title);
        item.setHorizontalAlignment(SwingConstants.LEADING);
        item.setContentAreaFilled(false);
        item.setOpaque(true);
        item.setBorderPainted(false);
        item.setBorder(Theme.padding(11, 11, 11, 8));
        item.setBackground(Theme.SURFACE);
        item.setForeground(Theme.TEXT);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setFont(item.getFont().deriveFont(Font.PLAIN, 14f));
        item.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));

        JPanel page = Theme.panel(new BorderLayout(0, 12));
        page.setBorder(Theme.padding(18, 24, 12, 24));
        JPanel heading = Theme.panel(new BorderLayout(10, 0));
        JPanel titleBlock = Theme.panel(new BorderLayout(0, 4));
        titleBlock.add(Theme.label(title, 24, Font.BOLD, Theme.TEXT), BorderLayout.NORTH);
        if (!instructions.isEmpty()) {
            titleBlock.add(Theme.label(instructions, 13, Font.PLAIN, Theme.MUTED), BorderLayout.SOUTH);
        }
        heading.add(titleBlock, BorderLayout.CENTER);
        JPanel headerActions = Theme.panel(new java.awt.FlowLayout(java.awt.FlowLayout.TRAILING, 0, 0));
        JButton reload = Theme.button("Refresh", false);
        reload.addActionListener(e -> refresh());
        headerActions.add(reload);
        heading.add(headerActions, BorderLayout.EAST);
        page.add(heading, BorderLayout.NORTH);
        page.add(body, BorderLayout.CENTER);

        Page entry = new Page(title, item, load);
        pages.add(entry);
        group.add(item);
        pageButtons.add(item);
        content.add(page, title);
        item.addActionListener(e -> showPage(entry));
    }

    private void showPage(Page page) {
        current = page;
        page.button().setSelected(true);
        for (Page entry : pages) {
            boolean selected = entry == page;
            entry.button().setBackground(selected ? Theme.SELECTED : Theme.SURFACE);
            entry.button().setForeground(selected ? Theme.TEAL : Theme.TEXT);
            entry.button().setFont(entry.button().getFont().deriveFont(selected ? Font.BOLD : Font.PLAIN));
        }
        ((CardLayout) content.getLayout()).show(content, page.title());
        refresh();
    }

    protected final void refresh() {
        safely(current.load());
    }

    protected final void safely(Runnable action) {
        try {
            action.run();
        } catch (InsFacDomain.ValidationException | UncheckedIOException error) {
            Forms.showError(this, error);
        }
    }

    protected final void mutate(Runnable action) {
        safely(() -> {
            action.run();
            refresh();
        });
    }

    protected final void form(Forms form, String title, String button, Runnable submit) {
        if (form.show(this, title, button, submit)) {
            refresh();
        }
    }

    protected final void action(TableView<?> table, String title, boolean primary, Runnable onClick) {
        JButton button = Theme.button(title, primary);
        button.addActionListener(e -> safely(onClick));
        table.actions().add(button);
    }

    protected final <T> void selectionAction(TableView<T> table, String title, boolean primary,
                                              Consumer<T> onClick) {
        action(table, title, primary, () -> {
            T selected = table.selected();
            if (selected == null) {
                throw new InsFacDomain.ValidationException("Select a row first.");
            }
            onClick.accept(selected);
        });
    }

    protected static TableView<InsFacDomain.FacilityIssue> issues(boolean includeReporter) {
        List<TableView.Column<InsFacDomain.FacilityIssue>> columns = new ArrayList<>();
        columns.add(TableView.text("Issue ID", 80, InsFacDomain.FacilityIssue::id));
        columns.add(TableView.text("Title", 160, InsFacDomain.FacilityIssue::title));
        columns.add(TableView.text("Location", 95, InsFacDomain.FacilityIssue::location));
        columns.add(TableView.text("Description", 205, InsFacDomain.FacilityIssue::description));
        columns.add(TableView.text("Status", 100, i -> i.status().toString()));
        if (includeReporter) {
            columns.add(TableView.text("Reported by", 100, InsFacDomain.FacilityIssue::instructorId));
        }
        columns.add(TableView.text("Updated", 140, i -> InsFacDomain.Formats.dateTime(i.updatedAt())));
        return new TableView<>("Search issues", columns);
    }

    protected static void showIssue(Component parent, InsFacDomain.FacilityIssue i) {
        Forms.message(parent, "Facility issue " + i.id(), """
                Title: %s
                Location: %s
                Reported by: %s
                Reported: %s
                Status: %s
                Officer: %s
                Updated: %s

                Problem
                %s

                Resolution notes
                %s
                """.formatted(i.title(), i.location(), i.instructorId(), InsFacDomain.Formats.dateTime(i.reportedAt()),
                i.status(), orDash(i.officerId()), InsFacDomain.Formats.dateTime(i.updatedAt()), i.description(),
                orDash(i.resolutionNotes())));
    }

    protected static String orDash(String value) {
        return value.isEmpty() ? "—" : value;
    }

    static final class TableView<T> extends JPanel {
        record Column<T>(String header, int width, Class<?> type, Function<T, ?> value) {
        }

        static <T> Column<T> text(String header, int width, Function<T, String> value) {
            return new Column<>(header, width, String.class, value);
        }

        static <T> Column<T> number(String header, int width, Class<? extends Number> type,
                                    Function<T, ? extends Number> value) {
            return new Column<>(header, width, type, value);
        }

        private final List<Column<T>> columns;
        private final JTable table;
        private final Model model;
        private final TableRowSorter<Model> sorter;
        private final JPanel toolbar = Theme.panel(new FlowLayout(FlowLayout.LEADING, 9, 4));
        private final JPanel actions = Theme.panel(new FlowLayout(FlowLayout.TRAILING, 6, 5));
        private final JLabel resultCount = Theme.label("0 results", 13, Font.PLAIN, Theme.MUTED);
        private final JTextField search = new JTextField(18);
        private List<T> rows = List.of();
        private int[] searchColumns;
        private Predicate<T> extraFilter = value -> true;
        private Consumer<List<T>> visibleRowsChanged = rows -> { };

        TableView(String searchLabel, List<Column<T>> columns) {
            super(new BorderLayout(0, 8));
            setOpaque(false);
            this.columns = List.copyOf(columns);
            model = new Model();
            table = new JTable(model) {
                @Override
                public boolean getScrollableTracksViewportWidth() {
                    return getParent() instanceof JViewport viewport
                            && viewport.getWidth() >= getPreferredSize().width;
                }
            };
            table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            sorter = new TableRowSorter<>(model);
            table.setRowSorter(sorter);
            table.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
            table.setFillsViewportHeight(true);
            table.setRowHeight(30);
            table.getTableHeader().setReorderingAllowed(false);
            table.getTableHeader().setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD, 13f));
            table.setShowHorizontalLines(true);
            table.setGridColor(Theme.LINE);
            table.setBackground(Theme.SURFACE);
            table.setSelectionBackground(Theme.SELECTED);
            table.setSelectionForeground(Theme.TEXT);
            table.getAccessibleContext().setAccessibleName("Results");
            for (int index = 0; index < columns.size(); index++) {
                var column = table.getColumnModel().getColumn(index);
                column.setPreferredWidth(columns.get(index).width());
                column.setMinWidth(Math.min(columns.get(index).width(), 68));
                column.setCellRenderer(new ValueRenderer());
            }

            if (searchLabel != null) {
                JLabel label = Theme.label(searchLabel, 13, Font.PLAIN, Theme.MUTED);
                Theme.labelFor(label, search);
                toolbar.add(label);
                toolbar.add(search);
            }
            add(toolbar, BorderLayout.NORTH);
            search.getDocument().addDocumentListener(new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent event) {
                    applyFilter();
                }

                @Override
                public void removeUpdate(DocumentEvent event) {
                    applyFilter();
                }

                @Override
                public void changedUpdate(DocumentEvent event) {
                    applyFilter();
                }
            });

            JScrollPane scroll = new JScrollPane(table);
            scroll.setColumnHeaderView(table.getTableHeader());
            scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
            scroll.getViewport().setBackground(Theme.SURFACE);
            add(scroll, BorderLayout.CENTER);

            JPanel footer = Theme.panel(new BorderLayout(8, 0));
            footer.add(resultCount, BorderLayout.WEST);
            footer.add(actions, BorderLayout.EAST);
            add(footer, BorderLayout.SOUTH);
        }

        JPanel toolbar() {
            return toolbar;
        }

        JPanel actions() {
            return actions;
        }

        void setRows(List<T> values) {
            rows = List.copyOf(values);
            model.fireTableDataChanged();
            applyFilter();
        }

        void setSearchColumns(int... indices) {
            searchColumns = indices.clone();
            applyFilter();
        }

        void setFilter(Predicate<T> filter) {
            extraFilter = filter;
            applyFilter();
        }

        void onVisibleRowsChanged(Consumer<List<T>> listener) {
            visibleRowsChanged = listener;
            applyFilter();
        }

        T selected() {
            int index = table.getSelectedRow();
            return index < 0 ? null : rows.get(table.convertRowIndexToModel(index));
        }

        private void applyFilter() {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            String[] words = query.isEmpty() ? new String[0] : query.split("\\s+");
            sorter.setRowFilter(new RowFilter<>() {
                @Override
                public boolean include(Entry<? extends Model, ? extends Integer> entry) {
                    T value = rows.get(entry.getIdentifier());
                    return extraFilter.test(value) && (words.length == 0 || containsWords(value, words));
                }
            });
            List<T> visible = new ArrayList<>();
            for (int index = 0; index < table.getRowCount(); index++) {
                visible.add(rows.get(table.convertRowIndexToModel(index)));
            }
            resultCount.setText(visible.size() + (visible.size() == 1 ? " result" : " results"));
            visibleRowsChanged.accept(List.copyOf(visible));
        }

        private boolean containsWords(T value, String[] words) {
            StringBuilder searchable = new StringBuilder();
            if (searchColumns == null || searchColumns.length == 0) {
                for (Column<T> column : columns) {
                    searchable.append(display(column.value().apply(value))).append(' ');
                }
            } else {
                for (int index : searchColumns) {
                    searchable.append(display(columns.get(index).value().apply(value))).append(' ');
                }
            }
            String content = searchable.toString().toLowerCase(Locale.ROOT);
            return Arrays.stream(words).allMatch(content::contains);
        }

        private static String display(Object value) {
            if (value == null) {
                return "—";
            }
            if (value instanceof BigDecimal money) {
                return InsFacDomain.Formats.money(money);
            }
            if (value instanceof Double decimal) {
                return String.format(Locale.ROOT, "%.2f", decimal);
            }
            return value.toString();
        }

        private final class Model extends AbstractTableModel {
            @Override
            public int getRowCount() {
                return rows.size();
            }

            @Override
            public int getColumnCount() {
                return columns.size();
            }

            @Override
            public String getColumnName(int column) {
                return columns.get(column).header();
            }

            @Override
            public Class<?> getColumnClass(int column) {
                return columns.get(column).type();
            }

            @Override
            public Object getValueAt(int row, int column) {
                return columns.get(column).value().apply(rows.get(row));
            }
        }

        private static final class ValueRenderer extends DefaultTableCellRenderer {
            ValueRenderer() {
                putClientProperty("html.disable", Boolean.TRUE);
            }

            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                            boolean focus, int row, int column) {
                super.getTableCellRendererComponent(table, display(value).replace('\n', ' ').replace('\r', ' '),
                        selected, focus, row, column);
                if (!focus) {
                    setBorder(Theme.padding(2, 8, 2, 8));
                }
                setHorizontalAlignment(value instanceof Number ? SwingConstants.RIGHT : SwingConstants.LEFT);
                if (!selected) {
                    setForeground(Theme.TEXT);
                    setBackground(row % 2 == 0 ? Theme.SURFACE : Theme.BACKGROUND);
                }
                return this;
            }
        }
    }

    static final class Forms extends JPanel {
        record Option<T>(T value, String description) {
            @Override
            public String toString() {
                return description;
            }
        }

        private int row;

        Forms() {
            super(new GridBagLayout());
            setOpaque(false);
        }

        void field(String name, JComponent input) {
            JLabel label = Theme.label(name, 14, Font.PLAIN, Theme.TEXT);
            Theme.labelFor(label, input);
            GridBagConstraints left = new GridBagConstraints();
            left.gridx = 0;
            left.gridy = row;
            left.anchor = GridBagConstraints.NORTHWEST;
            left.insets = new Insets(8, 0, 6, 14);
            add(label, left);

            GridBagConstraints right = new GridBagConstraints();
            right.gridx = 1;
            right.gridy = row++;
            right.weightx = 1;
            right.fill = GridBagConstraints.HORIZONTAL;
            right.insets = new Insets(3, 0, 3, 0);
            add(input, right);
        }

        JTextField line(String name, String value) {
            JTextField input = new JTextField(value, 22);
            field(name, input);
            return input;
        }

        JPasswordField password(String name) {
            JPasswordField input = new JPasswordField(22);
            field(name, input);
            return input;
        }

        JTextArea note(String name, String value) {
            JTextArea input = new JTextArea(value, 4, 23);
            input.setLineWrap(true);
            input.setWrapStyleWord(true);
            input.getAccessibleContext().setAccessibleName(name);
            field(name, new JScrollPane(input));
            return input;
        }

        <T> JComboBox<T> options(String name, T[] values, T selected) {
            JComboBox<T> choices = new JComboBox<>(values);
            choices.setSelectedItem(selected);
            disableHtml(choices);
            field(name, choices);
            return choices;
        }

        <T> JComboBox<Option<T>> pick(String name, List<T> values, Function<T, String> description) {
            JComboBox<Option<T>> choices = new JComboBox<>();
            for (T value : values) {
                choices.addItem(new Option<>(value, description.apply(value)));
            }
            disableHtml(choices);
            field(name, choices);
            return choices;
        }

        static <T> void disableHtml(JComboBox<T> choices) {
            javax.swing.DefaultListCellRenderer renderer = new javax.swing.DefaultListCellRenderer();
            renderer.putClientProperty("html.disable", Boolean.TRUE);
            choices.setRenderer(renderer);
        }

        static <T> T selected(JComboBox<T> choices) {
            int index = choices.getSelectedIndex();
            return index < 0 ? null : choices.getItemAt(index);
        }

        static <T> T chosen(JComboBox<Option<T>> choices) {
            Option<T> option = selected(choices);
            if (option == null) {
                throw new InsFacDomain.ValidationException("Choose an item to continue.");
            }
            return option.value();
        }

        boolean show(Component parent, String title, String button, Runnable save) {
            while (JOptionPane.showOptionDialog(parent, this, title, JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, new String[]{button, "Cancel"}, button) == 0) {
                try {
                    save.run();
                    return true;
                } catch (InsFacDomain.ValidationException error) {
                    showError(parent, error);
                } catch (UncheckedIOException error) {
                    showError(parent, error);
                }
            }
            return false;
        }

        static boolean confirm(Component parent, String title, String message) {
            JLabel label = Theme.label(message, 14, Font.PLAIN, Theme.TEXT);
            return JOptionPane.showConfirmDialog(parent, label, title, JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
        }

        static void message(Component parent, String title, String text) {
            JTextArea content = new JTextArea(text, 8, 36);
            content.setEditable(false);
            content.setLineWrap(true);
            content.setWrapStyleWord(true);
            content.setCaretPosition(0);
            JOptionPane.showMessageDialog(parent, new JScrollPane(content), title, JOptionPane.PLAIN_MESSAGE);
        }

        static void showError(Component parent, RuntimeException error) {
            if (error instanceof UncheckedIOException) {
                error.printStackTrace(System.err);
            }
            JLabel label = Theme.label(error.getMessage(), 14, Font.PLAIN, Theme.TEXT);
            JOptionPane.showMessageDialog(parent, label, "Unable to complete action", JOptionPane.WARNING_MESSAGE);
        }

        static int integer(JTextField field, String label) {
            try {
                return Integer.parseInt(field.getText().strip());
            } catch (NumberFormatException error) {
                throw new InsFacDomain.ValidationException(label + " must be a whole number.");
            }
        }

        static BigDecimal fee(JTextField field) {
            String value = field.getText().strip();
            if (!value.matches("[0-9]{1,6}(\\.[0-9]{1,2})?")) {
                throw new InsFacDomain.ValidationException("Enter a fee in RM with up to two decimal places, for example 30.00.");
            }
            return new BigDecimal(value);
        }

        static LocalDateTime startTime(JTextField field) {
            try {
                return LocalDateTime.parse(field.getText().strip(), InsFacDomain.Formats.DATE_TIME);
            } catch (DateTimeParseException invalid) {
                throw new InsFacDomain.ValidationException("Use a valid date and time in YYYY-MM-DD HH:mm format.");
            }
        }
    }

    static final class Theme {
        static final Color BACKGROUND = new Color(0xF1F5F8);
        static final Color SURFACE = Color.WHITE;
        static final Color NAVY = new Color(0x172D43);
        static final Color TEXT = new Color(0x162C3E);
        static final Color MUTED = new Color(0x526878);
        static final Color LINE = new Color(0xD4DFE6);
        static final Color TEAL = new Color(0x087260);
        static final Color SELECTED = new Color(0xDCEFE9);
        static final Color ERROR = new Color(0xA9282C);
        private static final Font BASE = new Font(Font.SANS_SERIF, Font.PLAIN, 14);

        private Theme() {
        }

        static void install() {
            try {
                UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
                // Swing's default look and feel is available on every supported runtime.
            }
            UIManager.put("defaultFont", BASE);
            UIManager.put("text", TEXT);
            UIManager.put("nimbusFocus", TEAL);
            UIManager.put("nimbusSelectionBackground", SELECTED);
            UIManager.put("nimbusSelectedText", TEXT);
            UIManager.getLookAndFeelDefaults().put("Table[Enabled+Selected].textForeground", TEXT);
            UIManager.getLookAndFeelDefaults().put("Table.selectionForeground", TEXT);
        }

        static JLabel label(String text, int size, int style, Color color) {
            JLabel label = new JLabel(text);
            label.putClientProperty("html.disable", Boolean.TRUE);
            label.setFont(BASE.deriveFont(style, (float) size));
            label.setForeground(color);
            return label;
        }

        static JPanel panel(LayoutManager layout) {
            JPanel panel = new JPanel(layout);
            panel.setOpaque(false);
            return panel;
        }

        static Border padding(int top, int left, int bottom, int right) {
            return BorderFactory.createEmptyBorder(top, left, bottom, right);
        }

        static JButton button(String text, boolean primary) {
            JButton button = new JButton(text);
            button.putClientProperty("html.disable", Boolean.TRUE);
            button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            if (primary) {
                button.setContentAreaFilled(false);
                button.setOpaque(true);
                button.setBackground(TEAL);
                button.setForeground(SURFACE);
                button.setBorder(padding(7, 13, 7, 13));
                button.setFont(BASE.deriveFont(Font.BOLD));
            }
            return button;
        }

        static void labelFor(JLabel label, JComponent component) {
            label.setLabelFor(component);
            component.getAccessibleContext().setAccessibleName(label.getText());
        }
    }
}
