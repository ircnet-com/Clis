package com.ircnet.service.clis.service;

import com.ircnet.service.clis.ChannelData;

import java.util.List;

/** Availability, counts and matches from the same search operation. */
public record ChannelSearchResult(int recordsTotal, List<ChannelData> channels, boolean available) {
    public ChannelSearchResult(int recordsTotal, List<ChannelData> channels) {
        this(recordsTotal, channels, true);
    }

    public static ChannelSearchResult unavailable() {
        return new ChannelSearchResult(0, List.of(), false);
    }

    public ChannelSearchResult {
        channels = List.copyOf(channels);
    }

    public int recordsFiltered() {
        return channels.size();
    }
}
