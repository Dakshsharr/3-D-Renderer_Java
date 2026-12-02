package app;

import db.ErrorEntry;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.KeyEvent;
import java.sql.SQLException;
import java.util.List;

/** File > Error Log: shows the error_log table, newest first. */
final class ErrorLogDialog extends JDialog {

    private static final long serialVersionUID = 1L;
    private static final String[] COLUMNS = { "Time", "Operation", "File / model", "Line", "Message" };

    private final transient ModelController controller;
    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JLabel summary = new JLabel(" ");

    ErrorLogDialog(JFrame owner, ModelController controller) {
        super(owner, "Error Log", false);
        this.controller = controller;

        JTable table = new JTable(tableModel);
        table.setRowHeight(22);
        int[] widths = { 140, 80, 150, 50, 420 };
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        JButton refresh = new JButton("Refresh");
        JButton clear = new JButton("Clear Log");
        JButton close = new JButton("Close");
        refresh.addActionListener(e -> refresh());
        clear.addActionListener(e -> clearLog());
        close.addActionListener(e -> setVisible(false));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(refresh);
        buttons.add(clear);
        buttons.add(close);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(summary, BorderLayout.WEST);
        bottom.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(new JScrollPane(table), BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);

        getRootPane().registerKeyboardAction(e -> setVisible(false),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        controller.addLibraryListener(() -> {
            if (isVisible()) {
                refresh();
            }
        });

        setSize(900, 340);
        setLocationRelativeTo(owner);
    }

    void showLog() {
        refresh();
        setVisible(true);
        toFront();
    }

    private void refresh() {
        List<ErrorEntry> entries;
        try {
            entries = controller.library().errorLog();
        } catch (SQLException e) {
            summary.setText("Could not read the error log: " + e.getMessage());
            return;
        }
        tableModel.setRowCount(0);
        for (ErrorEntry entry : entries) {
            tableModel.addRow(new Object[] {
                entry.getOccurredAt(),
                entry.getOperation(),
                entry.getFileName() == null ? "" : entry.getFileName(),
                entry.getLineNumber() == null ? "" : entry.getLineNumber(),
                entry.getMessage()
            });
        }
        summary.setText(entries.isEmpty() ? "No errors recorded."
                        : entries.size() + " error" + (entries.size() == 1 ? "" : "s") + " recorded.");
    }

    private void clearLog() {
        int answer = JOptionPane.showConfirmDialog(this, "Delete every entry in the error log?",
            "Clear error log", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            controller.library().clearErrorLog();
        } catch (SQLException e) {
            ModelController.showError(this, "Clear failed", e.getMessage());
        }
        refresh();
    }
}
