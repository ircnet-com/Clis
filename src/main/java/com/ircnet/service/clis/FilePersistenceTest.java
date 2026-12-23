package com.ircnet.service.clis;

import com.ircnet.service.clis.persistence.file.FilePersistenceServiceImpl;
import com.ircnet.service.clis.service.impl.ChannelServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class FilePersistenceTest {
    @TempDir
    Path directory;

    private Path file;
    private final Map<String, ChannelData> channels = new ConcurrentHashMap<>();
    private ChannelServiceImpl service;
    private FilePersistenceServiceImpl persistence;

    @BeforeEach
    void setUp() {
        file = directory.resolve("channels.json");
        ClisProperties properties = new ClisProperties();
        properties.setPersistence(new ClisProperties.Persistence());
        properties.getPersistence().setFile(file.toString());
        properties.setCache(new ClisProperties.Cache());
        service = new ChannelServiceImpl(channels, properties);
        persistence = new FilePersistenceServiceImpl(channels, service, properties, JsonMapper.builder().build());
    }

    @Test
    void readsLegacyCacheAndIgnoresUserCount() throws IOException {
        Files.writeString(file, """
            [{"name":"#IRC","topic":"Welcome","topicFrom":"Alice","modes":"+nt","userCount":42,"modificationDate":%d}]
            """.formatted(System.currentTimeMillis()));
        persistence.loadChannels();
        ChannelData channel = channels.get("#irc");
        assertNotNull(channel);
        assertEquals(0, channel.getUserCount());
        assertEquals("Welcome", channel.getTopic());
        assertEquals("Alice", channel.getTopicFrom());
    }

    @Test
    void corruptCacheDoesNotClearExistingData() throws IOException {
        service.updateTopic("#irc", "existing data", "alice");
        Files.writeString(file, "{broken");
        persistence.loadChannels();
        assertEquals("existing data", channels.get("#irc").getTopic());
    }

    @Test
    void savesOnlyCachedFieldsAndReloadsThemWithZeroUsers() throws IOException {
        service.beginBurst();
        service.updateOrInsert("#irc", 10);
        service.updateModes("#irc", "+nt");
        service.updateTopic("#irc", "Welcome", "alice");
        service.completeBurst();
        persistence.saveChannels();
        assertFalse(Files.readString(file).contains("userCount"));

        service.disconnected();
        channels.clear();
        persistence.loadChannels();
        assertEquals("Welcome", channels.get("#irc").getTopic());
        assertEquals(0, channels.get("#irc").getUserCount());
    }
}
