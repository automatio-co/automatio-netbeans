package ai.automatio.netbeans;

import ai.automatio.netbeans.AutomatioApi.Hit;
import ai.automatio.netbeans.AutomatioApi.Page;
import ai.automatio.netbeans.AutomatioApi.Task;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DocumentsTest {
    @Test
    public void webAddressTakesPublicPagesOnly() {
        assertEquals("https://example.com/a?b=c", Documents.webAddress(" example.com/a?b=c "));
        assertEquals("http://example.com", Documents.webAddress("http://example.com"));
        assertNull(Documents.webAddress("file:///etc/passwd"));
        assertNull(Documents.webAddress("two words"));
        assertNull(Documents.webAddress("localhost"));
    }

    @Test
    public void everyEndOfATaskSaysWhatHappened() {
        assertEquals("The answer.\n", Documents.result(new Task("a", "completed", " The answer. ", false)));
        assertTrue(Documents.result(new Task("a", "completed", null, false)).contains("without a written result"));
        assertTrue(Documents.result(new Task("a", "failed", "Half", false)).startsWith("Half\n\nThe task failed."));
        assertTrue(Documents.result(new Task("a", "awaiting_input", "Which one?", false)).contains("needs an answer from you"));
        assertTrue(Documents.result(new Task("a", "completed", "secret", true)).contains("does not hand this result"));
    }

    @Test
    public void listsHitsAsMarkdownLinks() {
        String text = Documents.hits("desks", List.of(new Hit("https://example.com/(1)", "The [best]\ndesks", "Three  of them"), new Hit("https://example.org", null, null)));
        assertEquals("# desks\n\n- [The best desks](<https://example.com/(1)>)\n  Three of them\n- [https://example.org](<https://example.org>)\n", text);
        assertTrue(Documents.hits("x", List.of()).contains("Nothing found"));
    }

    @Test
    public void namesTabsAndTasks() {
        assertEquals("a b.md", Documents.fileName("a/b"));
        assertEquals("First line", Documents.title("  First line\nsecond"));
        assertEquals(80, Documents.title("x".repeat(200)).length());
        assertEquals("# https://example.com\n\n<https://example.com>\n\nText\n", Documents.page(new Page("https://example.com", "", "Text")));
    }
}
