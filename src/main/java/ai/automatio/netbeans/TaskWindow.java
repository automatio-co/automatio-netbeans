package ai.automatio.netbeans;

import ai.automatio.netbeans.TaskList.Entry;

import org.netbeans.api.settings.ConvertAsProperties;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.HtmlBrowser;
import org.openide.util.ImageUtilities;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

import java.awt.BorderLayout;
import java.awt.EventQueue;
import java.awt.KeyboardFocusManager;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.MalformedURLException;
import java.net.URI;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

/** The window: a field for a task, and the list of the last ones. */
@ConvertAsProperties(dtd = "-//ai.automatio.netbeans//Tasks//EN", autostore = false)
@TopComponent.Description(preferredID = TaskWindow.ID, iconBase = Automatio.ICON, persistenceType = TopComponent.PERSISTENCE_ALWAYS)
@TopComponent.Registration(mode = "output", position = 5900, openAtStartup = false)
@ActionID(category = "Window", id = "ai.automatio.netbeans.TaskWindow")
@ActionReferences({@ActionReference(path = "Menu/Window", position = 905), @ActionReference(path = Commands.MENU, position = 100)})
@TopComponent.OpenActionRegistration(displayName = "Run Automatio Task", preferredID = TaskWindow.ID)
public final class TaskWindow extends TopComponent implements TaskList.Listener {
    static final String ID = "AutomatioTasks";

    private final JTextArea goal = new JTextArea(3, 40);
    private final JButton run = new JButton("Run Task");
    private final Rows rows = new Rows();
    private final JTable table = new JTable(rows);
    /** Stays the same until the text changes, so a second press after a lost answer starts no second task. */
    private String requestId = UUID.randomUUID().toString();

    public TaskWindow() {
        setName("Automatio");
        setToolTipText("Automatio AI Agent");
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        add(taskField(), BorderLayout.NORTH);
        add(taskTable(), BorderLayout.CENTER);
    }

    static void bringUp() {
        TopComponent window = WindowManager.getDefault().findTopComponent(ID);
        if (window == null) return;
        window.open();
        window.requestActive();
    }

    private JPanel taskField() {
        goal.setLineWrap(true);
        goal.setWrapStyleWord(true);
        goal.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null); // Tab goes on to the button
        goal.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        goal.getAccessibleContext().setAccessibleName("What should the agent do?");
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        goal.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, menuKey), "run");
        goal.getActionMap().put("run", action(this::start));
        goal.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                requestId = UUID.randomUUID().toString();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                insertUpdate(event);
            }

            @Override
            public void changedUpdate(DocumentEvent event) {}
        });

        run.addActionListener(event -> start());
        JButton key = new JButton(ImageUtilities.loadImageIcon("ai/automatio/netbeans/key.png", false));
        key.setToolTipText("Set Automatio API Key");
        key.getAccessibleContext().setAccessibleName("Set Automatio API Key");
        key.addActionListener(new Commands.SetKey());
        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        for (JButton button : List.of(run, key)) {
            button.setAlignmentY(TOP_ALIGNMENT);
            buttons.add(button);
        }
        buttons.add(Box.createHorizontalGlue(), 1);

        JPanel panel = new JPanel(new BorderLayout(6, 4));
        JLabel words = new JLabel("What should the agent do? It works at automatio.ai and does not see your files.");
        words.setLabelFor(goal);
        panel.add(words, BorderLayout.NORTH);
        panel.add(new JScrollPane(goal), BorderLayout.CENTER);
        panel.add(buttons, BorderLayout.EAST);
        return panel;
    }

    private JScrollPane taskTable() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(600);
        table.getColumnModel().getColumn(1).setPreferredWidth(160);
        table.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open");
        table.getActionMap().put("open", action(this::openSelected));
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) openSelected();
            }

            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) showMenu(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) showMenu(event);
            }
        });
        return new JScrollPane(table);
    }

    private void showMenu(MouseEvent event) {
        int row = table.rowAtPoint(event.getPoint());
        if (row < 0) return;
        table.setRowSelectionInterval(row, row);
        Entry entry = rows.entries.get(row);
        JPopupMenu menu = new JPopupMenu();
        menu.add("Open Result").addActionListener(click -> Screen.openResult(entry));
        menu.add("Open in Automatio").addActionListener(click -> openInBrowser(entry));
        menu.add("Remove from This List").addActionListener(click -> Automatio.get().tasks().forget(entry));
        menu.show(table, event.getX(), event.getY());
    }

    private static void openInBrowser(Entry entry) {
        try {
            HtmlBrowser.URLDisplayer.getDefault().showURL(URI.create(Documents.chatUrl(entry.jobId())).toURL());
        } catch (MalformedURLException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static AbstractAction action(Runnable work) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                work.run();
            }
        };
    }

    private void start() {
        String typed = goal.getText().strip();
        if (typed.isEmpty() || !run.isEnabled()) return;
        run.setEnabled(false);
        String sent = goal.getText();
        Screen.startTask(typed, Documents.title(typed), requestId, () -> {
            if (goal.getText().equals(sent)) goal.setText("");
        });
        Timer again = new Timer(1_500, event -> run.setEnabled(true));
        again.setRepeats(false);
        again.start();
    }

    private void openSelected() {
        int row = table.getSelectedRow();
        if (row >= 0) Screen.openResult(rows.entries.get(row));
    }

    @Override
    public void tasksChanged() {
        EventQueue.invokeLater(() -> {
            int row = table.getSelectedRow();
            String selected = row < 0 ? null : rows.entries.get(row).jobId();
            rows.show(Automatio.get().tasks().all());
            for (int now = 0; now < rows.entries.size(); now++) {
                if (rows.entries.get(now).jobId().equals(selected)) table.setRowSelectionInterval(now, now);
            }
        });
    }

    @Override
    protected void componentOpened() {
        Automatio.get().tasks().listen(this);
        tasksChanged();
    }

    @Override
    protected void componentClosed() {
        Automatio.get().tasks().unlisten(this);
    }

    @Override
    protected void componentActivated() {
        goal.requestFocusInWindow();
    }

    /** Called by the window system, which keeps the window over a restart. */
    void writeProperties(Properties properties) {
        properties.setProperty("version", "1.0");
    }

    void readProperties(Properties properties) {}

    private static final class Rows extends AbstractTableModel {
        private List<Entry> entries = List.of();

        void show(List<Entry> now) {
            entries = now;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return entries.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "Task" : "State";
        }

        @Override
        public Object getValueAt(int row, int column) {
            return column == 0 ? entries.get(row).title() : entries.get(row).label();
        }
    }
}
