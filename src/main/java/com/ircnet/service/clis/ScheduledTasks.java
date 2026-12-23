package com.ircnet.service.clis;

import com.ircnet.service.clis.persistence.PersistenceService;
import com.ircnet.service.clis.service.ChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Tasks that will be executed periodically.
 */
@Component
@Slf4j
public class ScheduledTasks {
  private final PersistenceService persistenceService;
  private final Map<String, ChannelData> channelMap;
  private final ChannelService channelService;

  public ScheduledTasks(PersistenceService persistenceService,
                        @Qualifier("channelMap") Map<String, ChannelData> channelMap,
                        ChannelService channelService) {
    this.persistenceService = persistenceService;
    this.channelMap = channelMap;
    this.channelService = channelService;
  }

  /**
   * Task for saving channels.
   */
  @Scheduled(fixedRateString = "${service.persistence.interval}")
  public void persistTask() {
    if (channelService.isReady()) {
      persistenceService.saveChannels();
    }
  }

  /**
   * Task for removing obsolete channels.
   */
  @Scheduled(fixedRate = 600000)
  public void cleanUpTask() {
    channelMap.keySet().forEach(key -> channelMap.computeIfPresent(key, (name, data) -> {
      if (channelService.isObsoleteChannel(data)) {
        log.debug("Removed obsolete channel {}", name);
        return null;
      }
      return data;
    }));
  }
}
