package com.ircnet.service.clis.service;

import com.ircnet.service.clis.ChannelData;

import java.util.List;

/** Counts and matches from the same visible channel snapshot. */
public record ChannelSearchResult(int recordsTotal, List<ChannelData> channels) {
    public ChannelSearchResult {
        channels = List.copyOf(channels);
    }

    public int recordsFiltered() {
        return channels.size();
    }
}
