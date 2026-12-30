package ai.automatio.netbeans;

import org.openide.DialogDescriptor;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.cookies.EditorCookie;
import org.openide.loaders.DataObject;

import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.UUID;
import javax.swing.BorderFactory;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.text.Document;

/** The commands of the plugin: in the menu Tools, Automatio, and found with the quick search. */
public final class Commands {
    static final String MENU = "Menu/Tools/Automatio";

    private Commands() {}

    @ActionID(category = "Tools", id = "ai.automatio.netbeans.RunTaskWithSelection")
    @ActionRegistration(displayName = "Run Automatio Task with Selection...")
    @ActionReferences({@ActionReference(path = MENU, position = 200), @ActionReference(path = "Editors/Popup", position = 5900)})
    public static final class RunTaskWithSelection implements ActionListener {
        private final EditorCookie editor;

        public RunTaskWithSelection(EditorCookie editor) {
            this.editor = editor;
        }

        @Override
        public void actionPerformed(ActionEvent event) {
            JEditorPane[] panes = editor.getOpenedPanes();
            String text = panes == null || panes.length == 0 ? null : panes[0].getSelectedText();
            if (text == null || text.isBlank()) {
                Screen.say("Select some text first.", NotifyDescriptor.INFORMATION_MESSAGE);
                return;
            }
            Object source = panes[0].getDocument().getProperty(Document.StreamDescriptionProperty);
            String fileName = source instanceof DataObject file ? file.getPrimaryFile().getNameExt() : "without a name";
            String typed = ask("Run Automatio Task with Selection", String.format(
                "<html>What should the agent do with this text?<br>The selected text (%,d characters) and the name of its file are sent to automatio.ai.", text.length()));
            if (typed != null) {
                Screen.startTask(Documents.goalWithSelection(typed, fileName, text), Documents.title(typed), UUID.randomUUID().toString(), TaskWindow::bringUp);
            }
        }
    }

    @ActionID(category = "Tools", id = "ai.automatio.netbeans.ReadPage")
    @ActionRegistration(displayName = "Read Web Page with Automatio...")
    @ActionReference(path = MENU, position = 300)
    public static final class ReadPage implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent event) {
            String typed = ask("Read Web Page with Automatio", "Address of a public page:");
            if (typed == null) return;
            String url = Documents.webAddress(typed);
            if (url == null) {
                Screen.say("This is not a web address: " + typed, NotifyDescriptor.WARNING_MESSAGE);
                return;
            }
            Screen.inBackground("Reading " + url, () -> Automatio.get().api().readPage(url),
                page -> Screen.openMarkdown(page.title() == null ? url : page.title(), Documents.page(page)));
        }
    }

    @ActionID(category = "Tools", id = "ai.automatio.netbeans.Search")
    @ActionRegistration(displayName = "Search the Web with Automatio...")
    @ActionReference(path = MENU, position = 400)
    public static final class Search implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent event) {
            String query = ask("Search the Web with Automatio", "What are you looking for?");
            if (query == null) return;
            Screen.inBackground("Searching the web", () -> Automatio.get().api().search(query),
                hits -> Screen.openMarkdown(query, Documents.hits(query, hits)));
        }
    }

    @ActionID(category = "Tools", id = "ai.automatio.netbeans.SetKey")
    @ActionRegistration(displayName = "Set Automatio API Key...")
    @ActionReference(path = MENU, position = 500, separatorBefore = 450)
    public static final class SetKey implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent event) {
            JPasswordField field = new JPasswordField(40);
            JPanel panel = new JPanel(new BorderLayout(0, 8));
            panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 4, 12));
            JLabel words = new JLabel("<html>Make a key at " + AutomatioApi.KEYS_URL
                + "<br>Tick Agent runs for tasks, and Data tools for search and pages.");
            words.setLabelFor(field);
            panel.add(words, BorderLayout.NORTH);
            panel.add(field, BorderLayout.CENTER);
            DialogDescriptor dialog = new DialogDescriptor(panel, "Automatio API Key");
            field.addAncestorListener(new FocusWhenShown());
            if (DialogDisplayer.getDefault().notify(dialog) != NotifyDescriptor.OK_OPTION) return;
            String key = new String(field.getPassword()).strip();
            if (key.isEmpty()) return;
            Screen.inBackground("Checking the Automatio API key", () -> {
                new AutomatioApi(key).testKey();
                Automatio.get().saveKey(key);
                return null;
            }, saved -> Screen.say("Your API key works and is saved.", NotifyDescriptor.INFORMATION_MESSAGE));
        }
    }

    private static String ask(String title, String question) {
        NotifyDescriptor.InputLine dialog = new NotifyDescriptor.InputLine(question, title);
        if (DialogDisplayer.getDefault().notify(dialog) != NotifyDescriptor.OK_OPTION) return null;
        String typed = dialog.getInputText().strip();
        return typed.isEmpty() ? null : typed;
    }
}
