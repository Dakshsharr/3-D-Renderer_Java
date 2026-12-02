package app;

import db.ModelRecord;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * File > Model Library: lists every model stored in the database and lets the
 * user upload, open, rename, recolour, export and delete them.
 */
final class ModelLibraryDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final transient ModelController controller;
    private final ModelTableModel tableModel = new ModelTableModel();
    private final JTable table = new JTable(tableModel);
    private final JTextField search = new JTextField(18);
    private final JLabel summary = new JLabel(" ");
    private final JButton openButton = new JButton("Open");
    private final JButton renameButton = new JButton("Rename...");
    private final JButton colourButton = new JButton("Colour...");
    private final JButton exportButton = new JButton("Export...");
    private final JButton deleteButton = new JButton("Delete");

    ModelLibraryDialog(JFrame owner, ModelController controller) {
        super(owner, "Model Library", false);
        this.controller = controller;

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(22);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setCellRenderer(new ColourRenderer());
        table.getColumnModel().getColumn(0).setMaxWidth(60);
        int[] widths = { 50, 170, 80, 80, 140, 140, 60 };
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        DefaultTableCellRenderer right = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void setValue(Object value) {
                setText(value instanceof Integer ? String.format("%,d", (Integer) value) : String.valueOf(value));
            }
        };
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        table.getColumnModel().getColumn(2).setCellRenderer(right);
        table.getColumnModel().getColumn(3).setCellRenderer(right);
        table.getColumnModel().getColumn(6).setCellRenderer(right);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && selected() != null) {
                    controller.openFromLibrary(selected().getId(), ModelLibraryDialog.this);
                }
            }
        });

        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { refresh(); }
        });

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Search by name:"));
        top.add(search);

        JButton uploadButton = new JButton("Upload...");
        JButton closeButton = new JButton("Close");
        uploadButton.addActionListener(e -> controller.chooseAndUpload(this));
        openButton.addActionListener(e -> controller.openFromLibrary(selected().getId(), this));
        renameButton.addActionListener(e -> controller.rename(selected(), this));
        colourButton.addActionListener(e -> controller.changeColour(selected(), this));
        exportButton.addActionListener(e -> controller.export(selected().getId(), selected().getName(), this));
        deleteButton.addActionListener(e -> controller.delete(selected(), this));
        closeButton.addActionListener(e -> setVisible(false));

        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        for (JButton button : new JButton[] { uploadButton, openButton, renameButton,
                                              colourButton, exportButton, deleteButton }) {
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, button.getPreferredSize().height));
            buttons.add(button);
            buttons.add(Box.createVerticalStrut(6));
        }
        buttons.add(Box.createVerticalGlue());
        closeButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        closeButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, closeButton.getPreferredSize().height));
        buttons.add(closeButton);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 2, 0, 0));
        bottom.add(summary, BorderLayout.WEST);

        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(top, BorderLayout.NORTH);
        content.add(new JScrollPane(table), BorderLayout.CENTER);
        content.add(buttons, BorderLayout.EAST);
        content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);

        getRootPane().registerKeyboardAction(e -> setVisible(false),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        controller.addLibraryListener(() -> {
            if (isVisible()) {
                refresh();
            }
        });

        setSize(900, 420);
        setLocationRelativeTo(owner);
        updateButtons();
    }

    /** Shows the window with fresh data from the database. */
    void showLibrary() {
        refresh();
        setVisible(true);
        toFront();
    }

    /** Re-runs the search query and keeps the same model selected if it still exists. */
    void refresh() {
        ModelRecord before = selected();
        List<ModelRecord> models;
        try {
            models = controller.library().search(search.getText());
        } catch (SQLException e) {
            summary.setText("Could not read the library: " + e.getMessage());
            return;
        }
        tableModel.setRows(models);

        long totalTriangles = 0;
        long totalVertices = 0;
        for (ModelRecord model : models) {
            totalTriangles += model.getTriangleCount();
            totalVertices += model.getVertexCount();
        }
        summary.setText(String.format("%d model%s  |  %,d vertices and %,d triangles stored in the database",
            models.size(), models.size() == 1 ? "" : "s", totalVertices, totalTriangles));

        if (before != null) {
            for (int row = 0; row < tableModel.getRowCount(); row++) {
                if (tableModel.rowAt(row).getId() == before.getId()) {
                    int viewRow = table.convertRowIndexToView(row);
                    if (viewRow >= 0) {
                        table.setRowSelectionInterval(viewRow, viewRow);
                    }
                    break;
                }
            }
        }
        updateButtons();
    }

    private ModelRecord selected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        return tableModel.rowAt(table.convertRowIndexToModel(viewRow));
    }

    private void updateButtons() {
        boolean any = selected() != null;
        openButton.setEnabled(any);
        renameButton.setEnabled(any);
        colourButton.setEnabled(any);
        exportButton.setEnabled(any);
        deleteButton.setEnabled(any);
    }

    private static final class ModelTableModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;
        private static final String[] COLUMNS = {
            "Colour", "Name", "Triangles", "Vertices", "Uploaded", "Last opened", "Opens"
        };

        private transient List<ModelRecord> rows = new ArrayList<>();

        void setRows(List<ModelRecord> rows) {
            this.rows = new ArrayList<>(rows);
            fireTableDataChanged();
        }

        ModelRecord rowAt(int row) {
            return rows.get(row);
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }

        @Override
        public Class<?> getColumnClass(int column) {
            switch (column) {
                case 0: case 2: case 3: case 6: return Integer.class;
                default: return String.class;
            }
        }

        @Override
        public Object getValueAt(int row, int column) {
            ModelRecord model = rows.get(row);
            switch (column) {
                case 0: return model.getColor();
                case 1: return model.getName();
                case 2: return model.getTriangleCount();
                case 3: return model.getVertexCount();
                case 4: return model.getUploadedAt();
                case 5: return model.getLastOpenedAt() == null ? "never" : model.getLastOpenedAt();
                case 6: return model.getOpenCount();
                default: return "";
            }
        }
    }

    /** Paints the colour column as a swatch. */
    private static final class ColourRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, "", isSelected, hasFocus, row, column);
            setBackground(new Color((Integer) value));
            setBorder(BorderFactory.createMatteBorder(3, 6, 3, 6,
                isSelected ? table.getSelectionBackground() : table.getBackground()));
            return this;
        }
    }
}
