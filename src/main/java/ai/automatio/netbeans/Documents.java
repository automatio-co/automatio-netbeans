package ai.automatio.netbeans;

import ai.automatio.netbeans.AutomatioApi.Hit;
import ai.automatio.netbeans.AutomatioApi.Page;
import ai.automatio.netbeans.AutomatioApi.Task;

import java.net.URI;
import java.util.List;

/** The words the plugin sends and the Markdown it opens. */
final class Documents {
    private static final int TITLE_LENGTH = 80;

    private Documents() {}

    static String goalWithSelection(String instructions, String fileName, String selection) {
        return instructions + "\n\nThe text this is about, from the file " + fileName + ":\n\n" + selection;
    }

    static String title(String typed) {
        String line = typed.strip().lines().findFirst().orElse("").strip();
        return line.length() <= TITLE_LENGTH ? line : line.substring(0, TITLE_LENGTH - 1) + "…";
    }

    static String chatUrl(String jobId) {
        return AutomatioApi.BASE_URL + "/chat/" + jobId;
    }

    static String result(Task task) {
        String link = "[Open the task in Automatio](" + chatUrl(task.jobId()) + ")";
        if (task.isWithheld()) return "Automatio does not hand this result to other apps. " + link + "\n";
        String result = task.result() == null ? "" : task.result().strip();
        String before = result.isEmpty() ? "" : result + "\n\n";
        return switch (task.status()) {
            case "completed" -> (result.isEmpty() ? "The task ended without a written result. " + link : result) + "\n";
            case "running" -> before + "The agent is still working. " + link + "\n";
            case "awaiting_input" -> before + "The agent needs an answer from you. " + link + "\n";
            case "cancelled" -> before + "The task was stopped. " + link + "\n";
            default -> before + "The task failed. " + link + "\n";
        };
    }

    static String page(Page page) {
        String title = page.title() == null || page.title().isBlank() ? page.url() : page.title();
        return "# " + title + "\n\n<" + page.url() + ">\n\n" + page.content().strip() + "\n";
    }

    static String hits(String query, List<Hit> hits) {
        StringBuilder text = new StringBuilder("# ").append(query).append("\n\n");
        if (hits.isEmpty()) return text.append("Nothing found. Try other words.\n").toString();
        for (Hit hit : hits) {
            String title = hit.title() == null || hit.title().isBlank() ? hit.url() : hit.title();
            text.append("- [").append(title.replaceAll("[\\[\\]\\s]+", " ").strip()).append("](<").append(hit.url()).append(">)\n");
            if (hit.description() != null && !hit.description().isBlank()) {
                text.append("  ").append(hit.description().replaceAll("\\s+", " ").strip()).append('\n');
            }
        }
        return text.toString();
    }

    /** A full web address from what was typed, or null when it is not one. */
    static String webAddress(String typed) {
        String text = typed.strip();
        try {
            URI address = URI.create(text.contains("://") ? text : "https://" + text);
            boolean isWeb = "https".equalsIgnoreCase(address.getScheme()) || "http".equalsIgnoreCase(address.getScheme());
            return isWeb && address.getHost() != null && address.getHost().contains(".") ? address.toString() : null;
        } catch (IllegalArgumentException notAnAddress) {
            return null;
        }
    }

    /** A name for the editor tab. */
    static String fileName(String title) {
        String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").strip();
        return (name.length() <= 50 ? name : name.substring(0, 49) + "…") + ".md";
    }
}
