package com.ircnet.service.clis;

import com.ircnet.library.service.AppVersionProvider;
import com.ircnet.library.service.connection.IRCServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spring configuration.
 */
@Configuration
@EnableScheduling
public class ClisConfiguration {
    @Bean
    public AppVersionProvider appVersionProvider(GitRevision gitRevision) {
        return () -> String.format("%s (%s)", Constants.VERSION, gitRevision.display());
    }

    @Bean
    public IRCServiceConnection ircServiceConnection(ClisProperties properties) {
        return new IRCServiceConnection(properties);
    }

    /**
     * Creates the shared channel map.
     *
     * @return A map containing immutable channel snapshots
     */
    @Bean
    public Map<String, ChannelData> channelMap() {
        return new ConcurrentHashMap<>();
    }

}
