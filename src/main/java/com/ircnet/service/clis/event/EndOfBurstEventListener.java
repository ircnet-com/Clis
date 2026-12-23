package com.ircnet.service.clis.event;

import com.ircnet.library.common.connection.SingletonIRCConnectionService;
import com.ircnet.library.common.event.AbstractEventListener;
import com.ircnet.library.service.event.EndOfBurstEvent;
import com.ircnet.service.clis.ChannelData;
import com.ircnet.service.clis.persistence.PersistenceService;
import com.ircnet.service.clis.service.ChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;

import java.util.Map;

/**
 * Event for EOB message.
 *
 * This event listener is used to measure the time for parsing a burst.
 */
@Component
@Slf4j
@Order
public class EndOfBurstEventListener extends AbstractEventListener<EndOfBurstEvent, SingletonIRCConnectionService> {
    private final Map<String, ChannelData> channelMap;
    private final PersistenceService persistenceService;
    private final ChannelService channelService;
    private final TaskScheduler taskScheduler;

    public EndOfBurstEventListener(SingletonIRCConnectionService ircConnectionService,
                                   @Qualifier("channelMap") Map<String, ChannelData> channelMap,
                                   PersistenceService persistenceService,
                                   ChannelService channelService,
                                   TaskScheduler taskScheduler) {
        super(ircConnectionService);
        this.channelMap = channelMap;
        this.persistenceService = persistenceService;
        this.channelService = channelService;
        this.taskScheduler = taskScheduler;
    }

    @Override
    protected void onEvent(EndOfBurstEvent event) {
        if(event.getIRCConnection().getBurstStart() != null) {
            long timeElapsed = (System.currentTimeMillis() - event.getIRCConnection().getBurstStart().getTime()) / 1000;
            log.info("Parsed burst in {} seconds. Currently {} channels.", timeElapsed, channelMap.size());
        }
        else {
            log.info("Parsed burst. Currently {} channels.", channelMap.size());
        }

        if (channelService.completeBurst()) {
            taskScheduler.schedule(persistenceService::saveChannels, Instant.now());
        }
    }
}
