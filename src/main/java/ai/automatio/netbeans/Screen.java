package ai.automatio.netbeans;

import ai.automatio.netbeans.AutomatioApi.ApiException;
import ai.automatio.netbeans.TaskList.Entry;

import org.netbeans.api.progress.ProgressHandle;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.cookies.EditorCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.modules.Places;
import org.openide.util.RequestProcessor;

import java.awt.EventQueue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.JEditorPane;

/** Work in the background and what the user gets to see of it. */
final class Screen {
    private static final RequestProcessor BACKGROUND = new RequestProcessor("Automatio", 4, true);

    private Screen() {}

    interface Work<T> {
        T run() throws ApiException;
    }

    /** Runs {@code work} behind a progress bar and gives its answer to {@code then} on the thread of the user interface. */
    static <T> void inBackground(String name, Work<T> work, Consumer<T> then) {
        AtomicBoolean isStopped = new AtomicBoolean();
        RequestProcessor.Task[] task = new RequestProcessor.Task[1];
        ProgressHandle progress = ProgressHandle.createHandle(name, () -> {
            isStopped.set(true);
            task[0].cancel();
            return true;
        });
        task[0] = BACKGROUND.create(() -> {
            progress.start();
            try {
                T answer = work.run();
                if (!isStopped.get()) EventQueue.invokeLater(() -> then.accept(answer));
            } catch (ApiException error) {
                if (!isStopped.get()) say(error.getMessage(), NotifyDescriptor.ERROR_MESSAGE);
            } finally {
                progress.finish();
            }
        });
        task[0].schedule(0);
    }

    static void startTask(String goal, String title, String requestId, Runnable then) {
        if (goal.length() > AutomatioApi.LONGEST_GOAL) {
            say(String.format("A task holds up to %,d characters, and this one has %,d. Take a smaller part.", AutomatioApi.LONGEST_GOAL, goal.length()),
                NotifyDescriptor.WARNING_MESSAGE);
            return;
        }
        inBackground("Starting the Automatio task", () -> {
            Automatio.get().tasks().start(goal, title, requestId);
            return null;
        }, done -> then.run());
    }

    static void openResult(Entry entry) {
        inBackground("Opening the result", () -> Automatio.get().api().getTask(entry.jobId()),
            task -> openMarkdown(entry.title(), Documents.result(task)));
    }

    /** Can be called on any thread. */
    static void say(String message, int kind) {
        NotifyDescriptor words = new NotifyDescriptor.Message(message, kind);
        words.setTitle("Automatio");
        DialogDisplayer.getDefault().notifyLater(words);
    }

    /** Opens the text in an editor that cannot be changed. The file is in the cache of the IDE, so the tab is still there after a restart. */
    static void openMarkdown(String title, String text) {
        try {
            Path file = Places.getCacheSubdirectory("automatio").toPath().resolve(Documents.fileName(title));
            Files.writeString(file, text, StandardCharsets.UTF_8);
            FileObject written = FileUtil.toFileObject(file.toFile());
            written.refresh();
            EditorCookie editor = DataObject.find(written).getLookup().lookup(EditorCookie.class);
            editor.openDocument();
            editor.open();
            JEditorPane[] panes = editor.getOpenedPanes();
            if (panes != null) for (JEditorPane pane : panes) pane.setEditable(false);
        } catch (IOException error) {
            say("The text could not be opened: " + error.getMessage(), NotifyDescriptor.ERROR_MESSAGE);
        }
    }
}
