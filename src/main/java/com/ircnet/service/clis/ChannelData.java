package com.ircnet.service.clis;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.Date;
import java.util.Objects;

/**
 * An immutable snapshot of a channel.
 */
@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ChannelData {
  private final String name;
  private final String topic;
  private final String topicFrom;
  private final String modes;
  private final int userCount;
  private final Date modificationDate;

  public ChannelData(String name) {
    this(name, null, null, "+", 0, null);
  }

  // A cache entry is not a live channel until the server supplies a user count.
  @JsonCreator
  public ChannelData(@JsonProperty("name") String name,
                     @JsonProperty("topic") String topic,
                     @JsonProperty("topicFrom") String topicFrom,
                     @JsonProperty("modes") String modes,
                     @JsonProperty("modificationDate") Date modificationDate) {
    this(name, topic, topicFrom, modes, 0, modificationDate);
  }

  private ChannelData(String name, String topic, String topicFrom, String modes,
                      int userCount, Date modificationDate) {
    this.name = Objects.requireNonNull(name, "name");
    this.topic = topic;
    this.topicFrom = topicFrom;
    this.modes = modes;
    this.userCount = userCount;
    this.modificationDate = modificationDate == null ? null : new Date(modificationDate.getTime());
  }

  public Date getModificationDate() {
    return modificationDate == null ? null : new Date(modificationDate.getTime());
  }

  public ChannelData withUserCount(int userCount, Date now) {
    return new ChannelData(name, topic, topicFrom, modes, userCount, now);
  }

  public ChannelData withModes(String modes, Date now) {
    return new ChannelData(name, topic, topicFrom, modes, userCount, now);
  }

  public ChannelData withTopic(String topic, String from, Date now) {
    String author = from != null || !Objects.equals(this.topic, topic) ? from : topicFrom;
    return new ChannelData(name, topic, author, modes, userCount, now);
  }
}
