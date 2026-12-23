package com.ircnet.service.clis.persistence.file;

import com.ircnet.service.clis.ChannelData;
import com.ircnet.service.clis.ChannelName;
import com.ircnet.service.clis.ClisProperties;
import com.ircnet.service.clis.persistence.PersistenceService;
import com.ircnet.service.clis.service.ChannelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Persists the channel topic cache without persisting live user counts.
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
        this.objectMapper = objectMapper;
    }

    @Override
    public synchronized void saveChannels() {
        if (!channelService.isReady()) {
            return;
        }

        Date now = new Date();
        List<CachedChannel> channels = new ArrayList<>(channelMap.values()).stream()
            .filter(data -> !channelService.isObsoleteChannel(data))
            .map(data -> CachedChannel.from(data, now))
            .toList();

        if (!channelService.isReady()) {
            return;
        }

        Path target = Path.of(properties.getPersistence().getFile()).toAbsolutePath();
        Path temporary = null;
        try {
            temporary = Files.createTempFile(target.getParent(), ".clis-", ".json.tmp");
            objectMapper.writeValue(temporary.toFile(), channels);
            // Do not fall back to a non-atomic overwrite if the filesystem
            // cannot provide an atomic move; the previous cache must survive.
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            log.info("Saved {} channels to {}", channels.size(), target);
        } catch (IOException | JacksonException e) {
            log.error("Failed to save channels to {}", target, e);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException e) {
                    log.warn("Failed to remove temporary cache {}", temporary, e);
                }
            }
        }
    }

    @Override
    public synchronized void loadChannels() {
        if (channelService.isReady()) {
            log.warn("Ignoring cache load while the live channel list is available");
            return;
        }

        Path file = Path.of(properties.getPersistence().getFile());
        Map<String, ChannelData> loaded = new HashMap<>();
        try (InputStream input = Files.newInputStream(file)) {
            List<CachedChannel> channels = objectMapper.readValue(input, new TypeReference<>() {});
            if (channels == null) {
                log.warn("Invalid channel cache in {}", file);
                return;
            }

            for (CachedChannel cached : channels) {
                if (cached == null || cached.name() == null || cached.name().isBlank()) {
                    log.warn("Invalid channel cache entry in {}", file);
                    return;
                }
                ChannelData channel = cached.toChannelData();
                if (!channelService.isObsoleteChannel(channel)) {
                    loaded.merge(ChannelName.key(channel.getName()), channel,
                        (a, b) -> a.getModificationDate().after(b.getModificationDate()) ? a : b);
                }
            }
        } catch (NoSuchFileException e) {
            log.info("No channel cache found at {}", file);
            return;
        } catch (IOException | JacksonException e) {
            log.warn("Failed to load channel cache from {}", file, e);
            return;
        }

        // Loading is done before the IRC connection starts.
        channelMap.clear();
        channelMap.putAll(loaded);
        log.info("Loaded {} channels from {}", loaded.size(), file);
    }
}
