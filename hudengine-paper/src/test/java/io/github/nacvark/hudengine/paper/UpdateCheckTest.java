package io.github.nacvark.hudengine.paper;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading GitHub's answer and deciding whether it is news.
 *
 * A wrong answer either way is visible on every server: a false alarm on every start, or a release
 * nobody hears about.
 */
class UpdateCheckTest {

    @Test
    void readsTheTagWithoutItsLeadingV() {
        String body = "{\"url\":\"https://api.github.com/repos/Nacvark/HUDEngine/releases/1\","
                + "\"tag_name\": \"v1.2.0\",\"name\":\"HUDEngine 1.2.0\",\"draft\":false}";
        assertEquals("1.2.0", UpdateCheck.latestVersion(body));
        assertEquals("1.2.0", UpdateCheck.latestVersion("{\"tag_name\":\"1.2.0\"}"));
    }

    @Test
    void aReleaseIsReportedOnceItHasBeenOutForADay() {
        String body = "{\"tag_name\":\"v1.2.0\",\"published_at\":\"2026-12-18T12:00:00Z\"}";
        assertFalse(UpdateCheck.settled(body, Instant.parse("2026-12-18T13:00:00Z")));
        assertFalse(UpdateCheck.settled(body, Instant.parse("2026-12-19T11:59:59Z")));
        assertTrue(UpdateCheck.settled(body, Instant.parse("2026-12-19T12:00:00Z")));
    }

    @Test
    void aResponseWithoutAReadableDateCountsAsSettled() {
        Instant now = Instant.parse("2026-12-18T13:00:00Z");
        assertTrue(UpdateCheck.settled("{\"tag_name\":\"v1.2.0\"}", now));
        assertTrue(UpdateCheck.settled("{\"published_at\":\"yesterday\"}", now));
    }

    @Test
    void aResponseWithoutATagIsNotAVersion() {
        assertNull(UpdateCheck.latestVersion("{\"message\":\"API rate limit exceeded\"}"));
    }

    @Test
    void aHigherNumberIsNewer() {
        assertTrue(UpdateCheck.isNewer("1.2.0", "1.1.0"));
        assertTrue(UpdateCheck.isNewer("2.0.0", "1.9.9"));
        assertTrue(UpdateCheck.isNewer("1.1.1", "1.1"));
    }

    @Test
    void numbersCompareAsNumbers() {
        assertTrue(UpdateCheck.isNewer("1.1.10", "1.1.9"));
        assertFalse(UpdateCheck.isNewer("1.1.9", "1.1.10"));
    }

    @Test
    void theSameOrAnOlderReleaseIsNotNews() {
        assertFalse(UpdateCheck.isNewer("1.1.0", "1.1.0"));
        assertFalse(UpdateCheck.isNewer("1.2", "1.2.0"));
        assertFalse(UpdateCheck.isNewer("1.0.0", "1.1.0"));
    }

    @Test
    void aReleaseIsNewerThanTheDevelopmentBuildOfTheSameNumber() {
        assertTrue(UpdateCheck.isNewer("1.2.0", "1.2.0-SNAPSHOT"));
        assertFalse(UpdateCheck.isNewer("1.1.0", "1.2.0-SNAPSHOT"));
        assertFalse(UpdateCheck.isNewer("1.2.0-SNAPSHOT", "1.2.0"));
    }

    @Test
    void somethingThatIsNotAVersionIsNeverNewer() {
        assertFalse(UpdateCheck.isNewer("latest", "1.1.0"));
        assertFalse(UpdateCheck.isNewer("1.2.0", "dev"));
        assertFalse(UpdateCheck.isNewer("99999999999999999999.0", "1.1.0"));
    }
}
