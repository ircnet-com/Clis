package com.ircnet.service.clis.persistence.file;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.ircnet.service.clis.ChannelData;

import java.util.Date;

/** Stable on-disk schema; live user counts are deliberately never cached. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties("userCount")
record CachedChannel(String name, String topic, String topicFrom, String modes, Date modificationDate) {
    static CachedChannel from(ChannelData data, Date now) {
        return new CachedChannel(data.getName(), data.getTopic(), data.getTopicFrom(), data.getModes(),
            data.getUserCount() > 0 ? now : data.getModificationDate());
    }

    ChannelData toChannelData() {
        return new ChannelData(name, topic, topicFrom, modes, modificationDate);
    }
}
