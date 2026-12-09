package io.quarkus.status.testing;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * Finds elements on a page the way people find them, by their role and accessible name or by their text, in the
 * style of <a href="https://testing-library.com/docs/queries/about">Testing Library</a>.
 * <p>
 * {@code getBy...} expects exactly one match and {@code getAllBy...} at least one. Names and texts are matched once
 * their whitespace is normalized: a string must match whole, a pattern only somewhere.
 */
public final class Screen {

    private static final Duration LOAD_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration LOAD_INTERVAL = Duration.ofSeconds(5);

    /**
     * The roles elements have without a role attribute: a subset of https://www.w3.org/TR/html-aria/.
     */
    private static final Map<String, String> IMPLICIT_ROLES = Map.of(
            "link", "a[href]",
            "heading", "h1, h2, h3, h4, h5, h6",
            "table", "table",
            "row", "tr",
            "cell", "td",
            "columnheader", "th",
            "img", "img[alt]",
            "button", "button",
            "list", "ul, ol",
            "listitem", "li");

    private final Element root;

    private Screen(Element root) {
        this.root = root;
    }

    /**
     * Loads a page, trying again until the page can be loaded or a timeout: the page may need some time to be ready.
     */
    public static Screen load(Supplier<String> page) {
        Instant deadline = Instant.now().plus(LOAD_TIMEOUT);
        while (true) {
            try {
                return new Screen(Jsoup.parse(page.get()));
            } catch (RuntimeException | AssertionError e) {
                if (Instant.now().isAfter(deadline)) {
                    throw e;
                }
            }
            try {
                Thread.sleep(LOAD_INTERVAL.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * Queries only inside the given element.
     */
    public static Screen within(Element element) {
        return new Screen(element);
    }

    public Element getByRole(String role, String name) {
        return single(getAllByRole(role, name), "role " + role + " and name \"" + name + "\"");
    }

    public List<Element> getAllByRole(String role) {
        return byRole(role, name -> true, "role " + role);
    }

    public List<Element> getAllByRole(String role, String name) {
        return byRole(role, name::equals, "role " + role + " and name \"" + name + "\"");
    }

    public List<Element> getAllByRole(String role, Pattern name) {
        return byRole(role, name.asPredicate(), "role " + role + " and name matching " + name);
    }

    public Element getByText(String text) {
        return single(byText(text::equals, "text \"" + text + "\""), "text \"" + text + "\"");
    }

    public List<Element> getAllByText(Pattern text) {
        return byText(text.asPredicate(), "text matching " + text);
    }

    /**
     * The name assistive technologies give the element: a simplification of https://www.w3.org/TR/accname/.
     */
    public static String accessibleName(Element element) {
        if (element.hasAttr("aria-label")) {
            return normalize(element.attr("aria-label"));
        }
        if (element.hasAttr("aria-labelledby")) {
            Element document = element.ownerDocument() != null ? element.ownerDocument() : element.root();
            return normalize(List.of(element.attr("aria-labelledby").split("\\s+")).stream()
                    .map(document::getElementById)
                    .filter(label -> label != null)
                    .map(Element::text)
                    .collect(Collectors.joining(" ")));
        }
        if (element.is("img")) {
            return normalize(element.attr("alt"));
        }
        return normalize(element.text());
    }

    private List<Element> byRole(String role, Predicate<String> name, String description) {
        List<Element> withRole = root.select("[role=" + role + "]" + implicitRoleSelector(role)).stream()
                .filter(element -> !element.hasAttr("role") || element.attr("role").equals(role))
                .toList();
        List<Element> matches = withRole.stream().filter(element -> name.test(accessibleName(element))).toList();
        if (matches.isEmpty()) {
            throw new AssertionError("No element with " + description + ". The elements with role " + role
                    + " are named: " + withRole.stream().map(Screen::accessibleName).limit(20).toList());
        }
        return matches;
    }

    private List<Element> byText(Predicate<String> text, String description) {
        // the deepest elements with the text, not their ancestors
        List<Element> matches = root.select("*:not(script, style)").stream()
                .filter(element -> text.test(normalize(element.text())))
                .filter(element -> element.children().stream().noneMatch(child -> text.test(normalize(child.text()))))
                .toList();
        if (matches.isEmpty()) {
            throw new AssertionError("No element with " + description);
        }
        return matches;
    }

    private static String implicitRoleSelector(String role) {
        String selector = IMPLICIT_ROLES.get(role);
        return selector != null ? ", " + selector : "";
    }

    private static Element single(List<Element> matches, String description) {
        if (matches.size() > 1) {
            throw new AssertionError(matches.size() + " elements with " + description + ", expected one");
        }
        return matches.get(0);
    }

    private static String normalize(String text) {
        return text.replace(' ', ' ').replaceAll("\\s+", " ").strip();
    }
}
