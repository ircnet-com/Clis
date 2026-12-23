package com.ircnet.service.clis.event;

import com.ircnet.library.common.connection.ConnectionStatus;
import com.ircnet.library.common.connection.SingletonIRCConnectionService;
import com.ircnet.library.common.event.AbstractEventListener;
import com.ircnet.library.common.event.ConnectionStatusChangedEvent;
import com.ircnet.service.clis.service.ChannelService;
import org.springframework.stereotype.Component;

@Component
@SuppressWarnings("rawtypes")
public class ConnectionStatusChangedEventListener
        extends AbstractEventListener<ConnectionStatusChangedEvent, SingletonIRCConnectionService> {
    private final ChannelService channelService;

    public ConnectionStatusChangedEventListener(SingletonIRCConnectionService ircConnectionService,
                                                ChannelService channelService) {
        super(ircConnectionService);
        this.channelService = channelService;
    }

    @Override
    protected void onEvent(ConnectionStatusChangedEvent event) {
        if (event.getNewStatus() == ConnectionStatus.DISCONNECTED) {
            channelService.disconnected();
        }
    }
}
