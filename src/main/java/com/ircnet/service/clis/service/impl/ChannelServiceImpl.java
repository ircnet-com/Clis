package com.ircnet.service.clis.service.impl;

import com.ircnet.service.clis.ChannelData;
import com.ircnet.service.clis.ChannelName;
import com.ircnet.service.clis.ClisProperties;
import com.ircnet.service.clis.constant.MatchType;
import com.ircnet.service.clis.constant.SortBy;
import com.ircnet.service.clis.constant.SortOrder;
import com.ircnet.service.clis.service.ChannelService;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOCase;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * {@inheritDoc}
 */
@Component
public class ChannelServiceImpl implements ChannelService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChannelServiceImpl.class);

    private final Map<String, ChannelData> channelMap;
    private final ClisProperties properties;

    // IRC events are dispatched serially by the connection thread.
    private volatile boolean ready;
    private volatile long generation;
    private boolean burstExpected;
    private final Set<String> burstTopics = new HashSet<>();

    public ChannelServiceImpl(@Qualifier("channelMap") Map<String, ChannelData> channelMap,
                              ClisProperties properties) {
        this.channelMap = channelMap;
        this.properties = properties;
    }

    @Override
    public void beginBurst() {
        disconnected();
        burstExpected = true;
    }

    @Override
    public boolean completeBurst() {
        if (!burstExpected) {
            return false;
        }

        // ircd sends TOPIC only for non-empty topics. A live channel without a
        // TOPIC in this authoritative burst no longer has the cached topic.
        Date now = new Date();
        channelMap.keySet().forEach(key -> channelMap.computeIfPresent(key, (name, data) ->
            data.getUserCount() > 0 && !burstTopics.contains(key)
                ? data.withTopic(null, null, now) : data));
        burstTopics.clear();
        burstExpected = false;
        generation++;
        ready = true;
        return true;
    }

    @Override
    public void disconnected() {
        ready = false;
        generation++;
        burstExpected = false;
        burstTopics.clear();

        Date now = new Date();
        channelMap.keySet().forEach(key -> channelMap.computeIfPresent(key, (name, data) ->
            data.getUserCount() > 0 ? data.withUserCount(0, now) : data));
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    @Override
    public void updateOrInsert(String name, int userCount) {
        channelMap.compute(ChannelName.key(name), (key, data) -> {
            Date now = new Date();
            ChannelData current = data == null ? new ChannelData(name) : data;
            // ircd sends CHANNEL followed by a full MODE for every live channel
            // during the initial burst. Do not trust cached modes until it does.
            if (burstExpected && current.getUserCount() == 0 && userCount > 0) {
                current = current.withModes(null, now);
            } else if (ready && current.getUserCount() == 0 && userCount > 0
                    && current.getModes() == null) {
                // In live operation, a newly created mode-less channel may not
                // receive any MODE event. Its initial state is "+".
                current = current.withModes("+", now);
            }
            return current.withUserCount(userCount, now);
        });
    }

    @Override
    public void updateModes(String name, String modes) {
        channelMap.compute(ChannelName.key(name), (key, data) ->
            (data == null ? new ChannelData(name) : data).withModes(modes, new Date()));
    }

    @Override
    public void updateTopic(String name, String topic, String from) {
        String key = ChannelName.key(name);
        if (burstExpected) {
            burstTopics.add(key);
        }
        channelMap.compute(key, (mapKey, data) ->
            (data == null ? new ChannelData(name) : data).withTopic(topic, from, new Date()));
    }

    @Override
    public Collection<ChannelData> find(String globalFilter, String channelFilter, MatchType chanFilterMatchType,
                                        String topicFilter, Integer minUsers, Integer maxUsers, SortBy sortBy,
                                        SortOrder sortOrder) {
        long searchGeneration = generation;
        if (!ready) {
            return List.of();
        }

        LOGGER.debug("Filtering channels for query: globalFilter={} channelFilter={} topic={} minUsers={} maxUsers={} sortBy={} sortOrder={}",
            globalFilter, channelFilter, topicFilter, minUsers, maxUsers, sortBy, sortOrder);
        Instant start = Instant.now();

        // Copy immutable values before filtering and sorting.
        Stream<Map.Entry<String, ChannelData>> stream = new HashMap<>(channelMap).entrySet().stream();

        /*
         * Remove channels which have no users.
         * These channels are stored only to keep the topic.
         */
        stream = stream.filter(e -> e.getValue().getUserCount() > 0);

        /*
         * Remove secret and private channels.
         * These channels are also stored only to keep the topic.
         */
        stream = stream
            .filter(e -> e.getValue().getModes() != null
                && e.getValue().getModes().indexOf('s') == -1 && e.getValue().getModes().indexOf('p') == -1);

        /*
         * Apply user count filters (optional).
         */
        if(minUsers != null) {
            stream = stream.filter(e -> e.getValue().getUserCount() >= minUsers);
        }

        if(maxUsers != null) {
            stream = stream.filter(e -> e.getValue().getUserCount() <= maxUsers);
        }

        /*
         * Apply global filter. Either channel name or topic must match.
         */
        if(!StringUtils.isBlank(globalFilter)) {
            stream = stream
                .filter(e -> (ChannelName.key(e.getValue().getName()).contains(ChannelName.key(globalFilter)))
                    || (e.getValue().getTopic() != null && StringUtils.containsIgnoreCase(e.getValue().getTopic(), globalFilter)));
        }

        /*
         * Apply channel name filter.
         */
        if(!StringUtils.isBlank(channelFilter)) {
            if(chanFilterMatchType == MatchType.REG_EXP) {
                stream = stream.filter(e -> FilenameUtils.wildcardMatch(ChannelName.key(e.getValue().getName()),
                    ChannelName.key(channelFilter), IOCase.SENSITIVE));
            }
            else {
                stream = stream.filter(e -> ChannelName.key(e.getValue().getName()).contains(ChannelName.key(channelFilter)));
            }
        }

        /*
         * Apply topic filter.
         */
        if(!StringUtils.isBlank(topicFilter)) {
            stream = stream.filter(e -> e.getValue().getTopic() != null
                && StringUtils.containsIgnoreCase(e.getValue().getTopic(), topicFilter));
        }

        Stream<ChannelData> channelDataStream = stream.map(e -> e.getValue());

        /*
         * Sorting.
         */
        Comparator<ChannelData> comparator;

        if(sortBy == null) {
          sortBy = SortBy.NAME;
        }

        switch (sortBy) {
            case USERCOUNT:
                comparator = Comparator.comparing(ChannelData::getUserCount);
                break;

            case NAME:
            default:
                comparator = Comparator.comparing(ChannelData::getName);
                break;
        }

        if(sortOrder == SortOrder.DESC) {
            comparator = comparator.reversed();
        }

        channelDataStream = channelDataStream.sorted(comparator);

        List<ChannelData> channelList = channelDataStream.collect(Collectors.toList());

        Instant finish = Instant.now();
        long timeElapsed = Duration.between(start, finish).toMillis();
        LOGGER.debug("Found {} channels in {} seconds", channelList.size(), timeElapsed / 1000.0);
        return ready && generation == searchGeneration ? channelList : List.of();
    }

    @Override
    public boolean isObsoleteChannel(ChannelData channelData) {
        return channelData.getUserCount() == 0 && (channelData.getModificationDate() == null
                || (System.currentTimeMillis() - channelData.getModificationDate().getTime() > properties.getCache().getEmptyChannelMaxAge()));
    }
}
