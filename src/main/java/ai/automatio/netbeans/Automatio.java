package ai.automatio.netbeans;

import ai.automatio.netbeans.AutomatioApi.ApiException;
import ai.automatio.netbeans.TaskList.Entry;

import org.netbeans.api.keyring.Keyring;
import org.openide.awt.NotificationDisplayer;
import org.openide.modules.Places;
import org.openide.util.ImageUtilities;
import org.openide.util.RequestProcessor;
import org.openide.windows.OnShowing;

import java.io.File;
import java.util.Arrays;

/** Holds the list of tasks for the time the IDE runs, and the API key in the keyring of the IDE. */
final class Automatio {
    static final String ICON = "ai/automatio/netbeans/automatio.png";
    private static final String KEY = "ai.automatio.netbeans.apiKey";

    private static Automatio instance;
    private final TaskList tasks;

    private Automatio() {
        tasks = new TaskList(new File(Places.getUserDirectory(), "var/automatio-tasks.json").toPath(), this::api);
        tasks.listen(new TaskList.Listener() {
            @Override
            public void tasksChanged() {}

            @Override
            public void taskEnded(Entry task) {
                NotificationDisplayer.getDefault().notify("Automatio: " + task.label(), ImageUtilities.loadImageIcon(ICON, false),
                    task.title(), click -> Screen.openResult(task));
            }
        });
    }

    static synchronized Automatio get() {
        if (instance == null) instance = new Automatio();
        return instance;
    }

    TaskList tasks() {
        return tasks;
    }

    /** Never on the thread of the user interface: the keyring can ask the user to unlock it. */
    AutomatioApi api() throws ApiException {
        char[] key = Keyring.read(KEY);
        if (key == null || key.length == 0) throw new ApiException("Set your API key first: the key button in the Automatio window.", 401);
        return new AutomatioApi(new String(key));
    }

    void saveKey(String key) throws ApiException {
        Keyring.save(KEY, key.toCharArray(), "API key of automatio.ai");
        char[] saved = Keyring.read(KEY);
        if (saved == null || !Arrays.equals(saved, key.toCharArray())) throw new ApiException("NetBeans could not save the key in its keyring.", 500);
    }

    /** Asks about the tasks that were running when the IDE was closed. */
    @OnShowing
    public static final class Start implements Runnable {
        @Override
        public void run() {
            RequestProcessor.getDefault().post(Automatio::get);
        }
    }
}
