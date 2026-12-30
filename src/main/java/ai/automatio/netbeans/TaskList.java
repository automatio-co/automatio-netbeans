package ai.automatio.netbeans;

import ai.automatio.netbeans.AutomatioApi.ApiException;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import org.openide.util.RequestProcessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Starts tasks, keeps the list of them over a restart, and asks how the running ones are doing. */
final class TaskList {
    private static final Logger LOG = Logger.getLogger(TaskList.class.getName());
    private static final int MOST_KEPT = 50;
    private static final long POLL_MS = 4_000;
    private static final long LONGEST_PAUSE_MS = 60_000;
    private static final int START_ATTEMPTS = 3;

    /** Called on a background thread. */
    interface Listener {
        void tasksChanged();

        /** Called once, when a task has ended or needs an answer. */
        default void taskEnded(Entry task) {}
    }

    /** Gives the client with the key of the moment. */
    interface Api {
        AutomatioApi get() throws ApiException;
    }

    /** One row of the list. The words of the selection and the result are not kept here. */
    record Entry(String jobId, String title, String status) {
        boolean isRunning() {
            return "running".equals(status);
        }

        String label() {
            return switch (status) {
                case "running" -> "Working";
                case "awaiting_input" -> "Needs an answer from you";
                case "completed" -> "Done";
                case "failed" -> "Failed";
                case "cancelled" -> "Stopped";
                default -> status;
            };
        }
    }

    private final Path file;
    private final Api api;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private int failures;

    private final RequestProcessor.Task poll = new RequestProcessor("Automatio tasks", 1, true).create(this::poll);

    TaskList(Path file, Api api) {
        this.file = file;
        this.api = api;
        try {
            if (Files.exists(file)) entries.addAll(List.of(new Gson().fromJson(Files.readString(file), Entry[].class)));
        } catch (IOException | JsonParseException | NullPointerException unreadable) {
            LOG.log(Level.WARNING, "The list of Automatio tasks could not be read, so it starts empty.", unreadable);
        }
        pollLater(1_000);
    }

    void stop() {
        poll.cancel();
    }

    void listen(Listener listener) {
        listeners.add(listener);
    }

    void unlisten(Listener listener) {
        listeners.remove(listener);
    }

    synchronized List<Entry> all() {
        return List.copyOf(entries);
    }

    /** Blocks until the task has a number. After a lost connection it asks again for the same task, not for a second one. */
    void start(String goal, String title, String requestId) throws ApiException {
        AutomatioApi client = api.get();
        AutomatioApi.Task started = null;
        for (int attempt = 1; started == null; attempt++) {
            try {
                started = client.startTask(goal, requestId);
            } catch (ApiException error) {
                if (!error.isPassing() || attempt == START_ATTEMPTS) throw error;
            }
        }
        Entry entry = new Entry(started.jobId(), title, started.status());
        synchronized (this) {
            entries.removeIf(other -> other.jobId().equals(entry.jobId()));
            entries.add(0, entry);
            while (entries.size() > MOST_KEPT) entries.remove(entries.size() - 1);
            failures = 0;
            save();
        }
        listeners.forEach(Listener::tasksChanged);
        pollLater(POLL_MS);
    }

    /** Removes a row from the list. The task itself stays in the account. */
    void forget(Entry entry) {
        synchronized (this) {
            entries.remove(entry);
            save();
        }
        listeners.forEach(Listener::tasksChanged);
    }

    private void pollLater(long pause) {
        if (all().stream().anyMatch(Entry::isRunning)) poll.schedule(pause);
    }

    private void poll() {
        List<Entry> ended = new ArrayList<>();
        boolean isUnreachable = false;
        for (Entry entry : all()) {
            if (!entry.isRunning()) continue;
            try {
                String status = api.get().getTask(entry.jobId()).status();
                if ("running".equals(status)) continue;
                Entry now = new Entry(entry.jobId(), entry.title(), status);
                synchronized (this) {
                    int row = entries.indexOf(entry);
                    if (row < 0) continue;
                    entries.set(row, now);
                    save();
                }
                ended.add(now);
            } catch (ApiException error) {
                // Offline, busy, or a key that was changed: the task goes on, so it is asked again later.
                isUnreachable = true;
                break;
            }
        }
        failures = isUnreachable ? failures + 1 : 0;
        pollLater(Math.min(POLL_MS << Math.min(failures, 5), LONGEST_PAUSE_MS));
        if (ended.isEmpty()) return;
        listeners.forEach(Listener::tasksChanged);
        for (Entry entry : ended) listeners.forEach(listener -> listener.taskEnded(entry));
    }

    private void save() {
        try {
            Files.writeString(file, new Gson().toJson(entries));
        } catch (IOException error) {
            LOG.log(Level.WARNING, "The list of Automatio tasks could not be saved.", error);
        }
    }
}
