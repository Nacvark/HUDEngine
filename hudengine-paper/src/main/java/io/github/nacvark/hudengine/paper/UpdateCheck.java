package io.github.nacvark.hudengine.paper;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Says in the console when a newer HUDEngine release is out.
 *
 * Asks GitHub for the latest release at startup and then once a day, and mentions each new version
 * once. Releases reach GitHub first and the other sites by hand afterwards, so a release is only
 * reported a day after it was published, when the message saying it is on every site holds.
 *
 * Every failure is silent. No network, a rate limit or a GitHub outage says nothing about the
 * server, and a warning about it every day would only bury the messages that matter.
 */
final class UpdateCheck {

    static final String RELEASES = "https://github.com/Nacvark/HUDEngine/releases/latest";

    /** How long a release is out before it is reported. */
    static final Duration SETTLE = Duration.ofDays(1);

    private static final URI LATEST = URI.create("https://api.github.com/repos/Nacvark/HUDEngine/releases/latest");
    private static final Pattern TAG = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?([^\"]+)\"");
    private static final Pattern PUBLISHED = Pattern.compile("\"published_at\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern VERSION = Pattern.compile("(\\d+(?:\\.\\d+)*)(.*)");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final long PERIOD_HOURS = 24;

    private final PluginLogger log;
    private final Messages messages;
    private final String installed;
    private final ScheduledTask task;
    private volatile String announced;

    private UpdateCheck(Plugin plugin, PluginLogger log, Messages messages) {
        this.log = log;
        this.messages = messages;
        this.installed = plugin.getPluginMeta().getVersion();
        this.task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> check(),
                0, PERIOD_HOURS, TimeUnit.HOURS);
    }

    static UpdateCheck start(Plugin plugin, PluginLogger log, Messages messages) {
        return new UpdateCheck(plugin, log, messages);
    }

    void stop() {
        task.cancel();
    }

    private void check() {
        String body = fetch();
        if (body == null) {
            return;
        }
        String latest = latestVersion(body);
        if (latest == null || latest.equals(announced) || !isNewer(latest, installed)
                || !settled(body, Instant.now())) {
            return;
        }
        announced = latest;
        log.info(messages.plain("console.update-available",
                "latest", latest, "current", installed, "url", RELEASES));
    }

    /**
     * The body of GitHub's answer, or null on any failure.
     *
     * The request timeout covers only the wait for the headers, so the whole exchange is bounded
     * separately. A body that stalls would otherwise hold this task, and every later check, forever.
     */
    private String fetch() {
        HttpRequest request = HttpRequest.newBuilder(LATEST)
                .timeout(TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                // GitHub asks API clients to name themselves in the User-Agent.
                .header("User-Agent", "HUDEngine/" + installed)
                .GET()
                .build();
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        CompletableFuture<HttpResponse<String>> pending =
                http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            HttpResponse<String> response = pending.get(TIMEOUT.toSeconds() * 2, TimeUnit.SECONDS);
            return response.statusCode() == 200 ? response.body() : null;
        } catch (TimeoutException | ExecutionException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            pending.cancel(true);
            http.shutdownNow();
        }
    }

    /** The version in a GitHub release response, without the tag's leading v, or null. */
    static String latestVersion(String json) {
        Matcher matcher = TAG.matcher(json);
        return matcher.find() ? matcher.group(1).strip() : null;
    }

    /**
     * Whether the release in this response has been out for {@link #SETTLE}. A response without a
     * readable publication time counts as settled, so a change in GitHub's format cannot silence the
     * check for good.
     */
    static boolean settled(String json, Instant now) {
        Matcher matcher = PUBLISHED.matcher(json);
        if (!matcher.find()) {
            return true;
        }
        try {
            return !Instant.parse(matcher.group(1)).plus(SETTLE).isAfter(now);
        } catch (DateTimeParseException e) {
            return true;
        }
    }

    /**
     * Whether {@code candidate} is a later release than {@code installed}.
     *
     * Numbers compare as numbers, so 1.1.10 is newer than 1.1.9. A build with a suffix, such as
     * 1.2.0-SNAPSHOT, comes before the release of the same number. Anything that does not start with
     * a version number is never newer.
     */
    static boolean isNewer(String candidate, String installed) {
        Matcher c = VERSION.matcher(candidate.strip());
        Matcher i = VERSION.matcher(installed.strip());
        if (!c.matches() || !i.matches()) {
            return false;
        }
        String[] cs = c.group(1).split("\\.");
        String[] is = i.group(1).split("\\.");
        try {
            for (int n = 0; n < Math.max(cs.length, is.length); n++) {
                long a = n < cs.length ? Long.parseLong(cs[n]) : 0;
                long b = n < is.length ? Long.parseLong(is[n]) : 0;
                if (a != b) {
                    return a > b;
                }
            }
        } catch (NumberFormatException e) {
            return false;
        }
        return c.group(2).isEmpty() && !i.group(2).isEmpty();
    }
}
