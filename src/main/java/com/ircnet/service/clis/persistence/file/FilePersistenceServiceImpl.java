package com.ircnet.service.clis.persistence.file;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.ircnet.service.clis.ChannelData;
import com.ircnet.service.clis.ChannelName;
import com.ircnet.service.clis.ClisProperties;
import com.ircnet.service.clis.persistence.PersistenceService;
import com.ircnet.service.clis.service.ChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Persists channels in a JSON file.
 */
@Component
@Slf4j
public class FilePersistenceServiceImpl implements PersistenceService {
  private final Map<String, ChannelData> channelMap;
  private final ChannelService channelService;
  private final ObjectMapper objectMapper;
  private final ClisProperties properties;

  public FilePersistenceServiceImpl(@Qualifier("channelMap") Map<String, ChannelData> channelMap,
                                    ChannelService channelService,
                                    ClisProperties properties,
                                    ObjectMapper objectMapper) {
    this.channelMap = channelMap;
    this.channelService = channelService;
    this.properties = properties;
    this.objectMapper = objectMapper.rebuild()
        .addMixIn(ChannelData.class, ChannelDataMixin.class)
        .build();
  }

  /**
   * Saves channels.
   */
  @Override
  public void saveChannels() {
    if(channelMap.isEmpty()) {
      return;
    }

    String fileName = properties.getPersistence().getFile();
    log.trace("Saving {} channels to {}", channelMap.values().size(), fileName);

    Collection<ChannelData> channels = channelMap.values()
            .stream().filter(e -> !channelService.isObsoleteChannel(e))
        .collect(Collectors.toList());

    File file = new File(fileName);

    try {
      objectMapper.writeValue(file, channels);
      log.info("Saved {} channels to {}", channels.size(), fileName);
    }
    catch (JacksonException e) {
      log.error("Failed to save channels", e);
    }
  }

  /**
   * Loads channels.
   */
  @Override
  public void loadChannels() {
    if(!channelMap.isEmpty()) {
      channelMap.clear();
    }

    String fileName = properties.getPersistence().getFile();
    log.trace("Loading channels from {}", fileName);

    List<ChannelData> channels;
    File file = new File(fileName);

    try {
      channels = objectMapper.readValue(file, new TypeReference<>() {});
    }
    catch (JacksonException e) {
      log.info("No channels could be loaded from {}", fileName);
      return;
    }

    channels.stream().filter(e -> !channelService.isObsoleteChannel(e)).forEach(e -> channelMap.put(ChannelName.key(e.getName()), e));
    log.info("Loaded {} channels from {}", channelMap.size(), fileName);
  }
}
