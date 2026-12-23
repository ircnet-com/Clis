package com.ircnet.service.clis;

import com.ircnet.service.clis.constant.MatchType;
import com.ircnet.service.clis.constant.SortBy;
import com.ircnet.service.clis.constant.SortOrder;
import com.ircnet.service.clis.service.ChannelSearchResult;
import com.ircnet.service.clis.service.impl.ChannelServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class ChannelServiceTest {
    private final Map<String, ChannelData> channels = new ConcurrentHashMap<>();
    private ChannelServiceImpl service;

    @BeforeEach
    void setUp() {
        ClisProperties properties = new ClisProperties();
        properties.setCache(new ClisProperties.Cache());
        service = new ChannelServiceImpl(channels, properties);
    }

    private ChannelSearchResult search(String mask) {
        return service.search(null, mask, MatchType.REG_EXP, null, null, null,
            SortBy.NAME, SortOrder.ASC);
    }

    private void liveChannel(String name, String modes, int count) {
        service.updateOrInsert(name, count);
        service.updateModes(name, modes);
    }

    @Test
    void preservesTopicAuthorOnlyForAnUnchangedTopic() {
        service.updateTopic("#irc", "hello", "alice");
        service.updateTopic("#irc", "hello", null);
        assertEquals("alice", channels.get("#irc").getTopicFrom());

        service.updateTopic("#irc", "new", null);
        assertNull(channels.get("#irc").getTopicFrom());
        service.updateTopic("#irc", null, null);
        assertNull(channels.get("#irc").getTopic());
    }

    @Test
    void publishesOnlyPublicChannelsAfterTheBurst() {
        service.beginBurst();
        liveChannel("#public", "+nt", 5);
        liveChannel("#secret", "+s", 4);
        liveChannel("#private", "+p", 3);
        service.updateOrInsert("#unknown", 2);
        assertTrue(search("*").channels().isEmpty());

        assertTrue(service.completeBurst());
        assertEquals(List.of("#public"), search("*").channels().stream().map(ChannelData::getName).toList());
        // The IRCd does not always send MODE for a newly created mode-less channel.
        service.updateOrInsert("#new", 1);
        assertEquals("+", channels.get("#new").getModes());
        assertEquals(2, search("*").recordsTotal());
    }

    @Test
    void reconnectDropsMissingLiveChannelsAndReconcilesBurstTopics() {
        service.beginBurst();
        liveChannel("#gone", "+", 8);
        service.updateTopic("#gone", "cached topic", "alice");
        liveChannel("#present", "+", 5);
        service.updateTopic("#present", "old topic", "bob");
        service.completeBurst();

        service.disconnected();
        assertTrue(search("*").channels().isEmpty());
        assertEquals(0, channels.get("#gone").getUserCount());
        assertEquals("cached topic", channels.get("#gone").getTopic());

        service.beginBurst();
        liveChannel("#present", "+", 3); // no TOPIC means an empty topic in this burst
        service.completeBurst();
        assertEquals(1, search("*").recordsTotal());
        assertNull(channels.get("#present").getTopic());
        assertNull(channels.get("#present").getTopicFrom());
        assertEquals(0, channels.get("#gone").getUserCount());
    }

    @Test
    void foldsAsciiCaseWithoutMergingDistinctPunctuation() {
        service.beginBurst();
        liveChannel("#Hello[", "+", 3);
        service.updateOrInsert("#hELLO[", 4);
        liveChannel("#hello{", "+", 5);
        service.completeBurst();

        assertEquals(2, channels.size());
        assertEquals(4, channels.get("#hello[").getUserCount());
        assertEquals(1, search("#HELLO[").recordsFiltered());
        assertNotEquals(ChannelName.key("#foo^"), ChannelName.key("#foo~"));
        assertNotEquals(ChannelName.key("#Ä"), ChannelName.key("#ä"));
    }

    @Test
    void anUpdateDoesNotMutateAPublishedSnapshot() {
        service.beginBurst();
        liveChannel("#irc", "+", 2);
        service.completeBurst();
        ChannelData old = search("*").channels().get(0);
        Date timestamp = old.getModificationDate();
        timestamp.setTime(0);
        assertNotEquals(0, old.getModificationDate().getTime());

        service.updateOrInsert("#irc", 10);
        assertEquals(2, old.getUserCount());
        assertEquals(10, search("*").channels().get(0).getUserCount());
    }
}
