package com.ircnet.service.clis.event;

import com.ircnet.library.common.connection.SingletonIRCConnectionService;
import com.ircnet.library.common.event.AbstractEventListener;
import com.ircnet.library.service.event.ServSetEvent;
import com.ircnet.service.clis.service.ChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ServSetEventListener extends AbstractEventListener<ServSetEvent, SingletonIRCConnectionService> {
    // SERVICE_WANT_MODE | SERVICE_WANT_CHANNEL | SERVICE_WANT_VCHANNEL | SERVICE_WANT_TOPIC
    private static final int REQUIRED_FLAGS = 0xf000;

    private final ChannelService channelService;

    public ServSetEventListener(SingletonIRCConnectionService ircConnectionService,
                                ChannelService channelService) {
        super(ircConnectionService);
        this.channelService = channelService;
    }

    @Override
    protected void onEvent(ServSetEvent event) {
        long burstFlags = event.getIRCConnection().getServiceConfiguration().getBurstFlags();
        if ((event.getAcceptedSettings() & REQUIRED_FLAGS) == REQUIRED_FLAGS
                && (burstFlags & REQUIRED_FLAGS) == REQUIRED_FLAGS) {
            channelService.beginBurst();
        } else {
            channelService.disconnected();
            log.warn("Required channel service flags are missing; channel listing remains unavailable");
        }
    }
}
