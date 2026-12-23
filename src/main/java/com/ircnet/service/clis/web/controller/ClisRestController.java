package com.ircnet.service.clis.web.controller;

import com.ircnet.service.clis.ChannelData;
import com.ircnet.service.clis.ClisProperties;
import com.ircnet.service.clis.constant.FilterBy;
import com.ircnet.service.clis.constant.MatchType;
import com.ircnet.service.clis.constant.SortBy;
import com.ircnet.service.clis.constant.SortOrder;
import com.ircnet.service.clis.service.ChannelSearchResult;
import com.ircnet.service.clis.service.ChannelService;
import com.ircnet.service.clis.web.datatables.*;
import com.ircnet.service.clis.web.dto.ChannelDTO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@RestController
@CrossOrigin(origins = "*")
public class ClisRestController {
    private final ChannelService channelService;
    private final ClisProperties properties;

    public ClisRestController(ChannelService channelService, ClisProperties properties) {
        this.channelService = channelService;
        this.properties = properties;
    }

    @PostMapping("/")
    public DTResponse<ChannelDTO> postList(@RequestBody DTRequest input) {
        int start = input.getStart() == null ? 0 : input.getStart();
        int length = input.getLength() == null ? 10 : input.getLength();
        if (start < 0 || length < -1) {
            throw badRequest("Invalid start or length");
        }

        SortBy sortBy = SortBy.NAME;
        SortOrder sortOrder = SortOrder.ASC;
        List<Column> columns = input.getColumns() == null ? List.of() : input.getColumns();
        if (input.getOrder() != null && !input.getOrder().isEmpty()) {
            Order order = input.getOrder().get(0);
            if (order != null && order.getColumn() != null
                    && order.getColumn() >= 0 && order.getColumn() < columns.size()) {
                Column column = columns.get(order.getColumn());
                if (column != null && !Boolean.FALSE.equals(column.getOrderable())) {
                    sortBy = parseEnum(SortBy.class, column.getData(), SortBy.NAME);
                    sortOrder = parseEnum(SortOrder.class, order.getDir(), SortOrder.ASC);
                }
            }
        }

        String searchTerm = input.getSearch() == null ? null : input.getSearch().getValue();
        String channelFilter = null;
        String topicFilter = null;
        for (Column column : columns) {
            if (column == null || Boolean.FALSE.equals(column.getSearchable()) || column.getSearch() == null) {
                continue;
            }
            if (FilterBy.NAME.name().equalsIgnoreCase(column.getData())) {
                channelFilter = column.getSearch().getValue();
            } else if (FilterBy.TOPIC.name().equalsIgnoreCase(column.getData())) {
                topicFilter = column.getSearch().getValue();
            }
        }

        ChannelSearchResult result = channelService.search(searchTerm, channelFilter,
            MatchType.CONTAINS, topicFilter, null, null, sortBy, sortOrder);
        return response(input.getDraw() == null ? 0 : input.getDraw(), result, start, length);
    }

    @GetMapping("/")
    public DTResponse<ChannelDTO> getList(
            @RequestParam(name = "name", required = false) String channelFilter,
            @RequestParam(name = "topic", required = false) String topicFilter,
            @RequestParam(name = "min", required = false) Integer minUsers,
            @RequestParam(name = "max", required = false) Integer maxUsers,
            @RequestParam(name = "start", defaultValue = "0") int start,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "sortby", required = false) String sortByParam,
            @RequestParam(name = "order", required = false) String sortOrderParam) {
        if (start < 0 || (size != null && size < 0)) {
            throw badRequest("Invalid start or size");
        }
        if ((minUsers != null && minUsers < 0) || (maxUsers != null && maxUsers < 0)
                || (minUsers != null && maxUsers != null && minUsers > maxUsers)) {
            throw badRequest("Invalid user count range");
        }

        ChannelSearchResult result = channelService.search(null, channelFilter, MatchType.REG_EXP,
            topicFilter, minUsers, maxUsers,
            parseEnum(SortBy.class, sortByParam, SortBy.NAME),
            parseEnum(SortOrder.class, sortOrderParam, SortOrder.ASC));
        return response(0, result, start, size == null ? -1 : size);
    }

    private DTResponse<ChannelDTO> response(int draw, ChannelSearchResult result, int start, int length) {
        if (!result.available()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Channel list temporarily unavailable");
        }

        List<ChannelData> channels = result.channels();
        int limit = length == -1 ? channels.size() : length;
        int configuredLimit = properties.getRest().getMaxResults();
        if (configuredLimit > 0) {
            limit = Math.min(configuredLimit, limit);
        }

        int from = Math.min(start, channels.size());
        int to = (int) Math.min(channels.size(), (long) from + limit);
        List<ChannelDTO> page = channels.subList(from, to).stream().map(ChannelDTO::new).toList();
        return new DTResponse<>(draw, result.recordsTotal(), result.recordsFiltered(), page);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback) {
        if (value != null) {
            try {
                return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Preserve the default for unsupported sort columns or directions.
            }
        }
        return fallback;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
