package io.github.nacvark.hudengine.paper;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Reading pack.max-format from a config.yml that an earlier release wrote.
 *
 * config.yml is copied once and never updated, so a value it holds may be a default that has since
 * moved on rather than a choice anyone made.
 */
class PackFormatConfigTest {

    private static final int CURRENT = 104;

    @Test
    void theValueEarlierReleasesShippedReadsAsTheCurrentDefault() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("pack.max-format", 99);

        assertEquals(CURRENT, HudEnginePlugin.maxPackFormat(config, CURRENT));
    }

    @Test
    void aMissingValueReadsAsTheCurrentDefault() {
        assertEquals(CURRENT, HudEnginePlugin.maxPackFormat(new YamlConfiguration(), CURRENT));
    }

    @Test
    void anyOtherValueIsKept() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("pack.max-format", 97);

        assertEquals(97, HudEnginePlugin.maxPackFormat(config, CURRENT));
    }
}
