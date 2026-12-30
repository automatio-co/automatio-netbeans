package ai.automatio.netbeans;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.automatio.netbeans.AutomatioApi.ApiException;
import ai.automatio.netbeans.TaskList.Entry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The list of tasks and the calls, with a stand-in for the API. */
class TaskListTest {
    private static final String STARTED = "{\"jobId\":\"job-1\",\"status\":\"running\"}";
    private static final String DONE = "{\"jobId\":\"job-1\",\"status\":\"completed\",\"result\":\"# Three desks\"}";

    private StandIn standIn;
    private AutomatioApi api;
    private Path file;
    private TaskList tasks;

    @BeforeEach
    void setUp() throws Exception {
        standIn = new StandIn();
        api = new AutomatioApi("test-key", standIn.url());
        file = Files.createTempFile("tasks", ".json");
        Files.writeString(file, "[]");
        tasks = new TaskList(file, () -> api);
    }

    @AfterEach
    void tearDown() throws Exception {
        tasks.stop();
        standIn.close();
        Files.delete(file);
    }

    private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long end = System.currentTimeMillis() + 20_000;
        while (!condition.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < end, "Waited 20 seconds");
            Thread.sleep(20);
        }
    }

    @Test
    void aTaskIsStartedFollowedAndKept() throws Exception {
        standIn.answers(200, STARTED).answers(200, DONE);
        tasks.start("Compare three desks", "Three desks", "request-1");
        assertEquals("/api/v1/agent", standIn.requests.get(0).path());
        assertEquals("Bearer test-key", standIn.requests.get(0).key());
        assertTrue(standIn.requests.get(0).body().contains("\"goal\":\"Compare three desks\""));

        waitUntil(() -> "completed".equals(tasks.all().get(0).status()));
        assertEquals(List.of(new Entry("job-1", "Three desks", "completed")), new TaskList(file, () -> api).all());
        assertEquals("/api/v1/agent/job-1", standIn.requests.get(1).path());
    }

    @Test
    void aLostAnswerNeverStartsASecondTask() throws Exception {
        standIn.answers(502, "").answers(200, STARTED);
        tasks.start("goal", "title", "request-1");
        assertEquals(2, standIn.requests.stream().filter(request -> request.body().contains("\"idempotencyKey\":\"request-1\"")).count());
        assertEquals(1, tasks.all().size());
    }

    @Test
    void aRefusalSaysWhatToDo() {
        standIn.answers(402, "{\"error\":\"No credits left\",\"remedy\":{\"action\":\"Add credits.\"}}");
        ApiException error = assertThrows(ApiException.class, () -> tasks.start("goal", "title", "request-1"));
        assertEquals("No credits left. Add credits.", error.getMessage());
        assertEquals(1, standIn.requests.size());
        assertTrue(tasks.all().isEmpty());
    }

    @Test
    void pagesAndSearches() throws Exception {
        standIn.answers(200, "{\"data\":{\"title\":\"Example\",\"content\":\"Text\"}}")
            .answers(200, "{\"_storedFull\":{\"rows\":1},\"preview\":\"T\"}")
            .answers(200, "{\"data\":{\"results\":[{\"url\":\"https://example.com\",\"title\":\"Example\"}]}}");
        assertEquals("Text", api.readPage("https://example.com").content());
        assertTrue(assertThrows(ApiException.class, () -> api.readPage("https://example.com")).getMessage().startsWith("This page is too long"));
        assertEquals("https://example.com", api.search("example").get(0).url());
    }

    @Test
    void noAnswerIsAPassingProblem() {
        assertTrue(assertThrows(ApiException.class, () -> new AutomatioApi("test-key", "http://127.0.0.1:1").testKey()).isPassing());
        assertEquals(401, assertThrows(ApiException.class, () -> new AutomatioApi("two\nlines", standIn.url()).testKey()).status);
    }
}
