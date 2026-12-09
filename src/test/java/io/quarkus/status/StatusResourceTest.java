package io.quarkus.status;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Pattern;

import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import io.quarkus.status.testing.Screen;
import io.quarkus.test.junit.QuarkusTest;

/**
 * Checks that the pages show what GitHub tells about the CI jobs, so these tests need a GitHub token.
 */
@QuarkusTest
@EnabledIfEnvironmentVariable(named = "STATUS_TOKEN", matches = ".+", disabledReason = "The status is read from GitHub, which needs a token in STATUS_TOKEN")
public class StatusResourceTest {

    private static final List<String> SECTIONS = List.of("Main Builds", "Reproducibility Checks", "Platform", "Quarkiverse");
    private static final Pattern JOB = Pattern.compile("^\\[(CI|Reproducibility checks)\\] - ");

    @Test
    public void statusPageListsTheJobsOfEachSection() {
        Screen screen = Screen.load(() -> page("/"));

        for (String section : SECTIONS) {
            screen.getByRole("link", section);

            Element table = screen.getByRole("columnheader", section).closest("table");
            List<Element> jobs = Screen.within(table).getAllByRole("link", JOB);
            assertThat(jobs).allSatisfy(job -> assertThat(job.attr("href")).startsWith("https://github.com/"));
        }
    }

    @Test
    public void statusPageLinksToTheIssuePages() {
        Screen screen = Screen.load(() -> page("/"));

        assertThat(screen.getByRole("link", "Issues Deep Dive").attr("href")).isEqualTo("/bugs/");
        assertThat(screen.getByRole("link", "Issues Per Area").attr("href")).isEqualTo("/bugs/per-area/");
    }

    private static String page(String path) {
        return given().get(path).then().statusCode(200).extract().asString();
    }
}
